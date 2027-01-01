import Foundation

/// A JSON document that keeps its key order when written and forgives what people and AI
/// assistants get wrong when read: comments, trailing commas, unquoted keys and words, and
/// numbers in quotes. `JSONDecoder` accepts only part of that, even with JSON5 enabled.
enum JSONValue: Hashable, Sendable {
    case object([Member])
    case array([JSONValue])
    case string(String)
    /// Anything unquoted: a number, `true`, `false`, or a bare word.
    case literal(String)
    case null

    struct Member: Hashable, Sendable {
        var key: String
        var value: JSONValue
    }

    static func number(_ value: Int) -> JSONValue { .literal(String(value)) }

    /// Rounded to two decimals, without a trailing ".0".
    static func number(_ value: Double) -> JSONValue {
        let rounded = (value * 100).rounded() / 100
        return .literal(rounded == rounded.rounded() && abs(rounded) < 1e15 ? String(Int(rounded)) : String(rounded))
    }

    /// Builds an object, leaving out members without a value.
    static func members(_ members: KeyValuePairs<String, JSONValue?>) -> JSONValue {
        .object(members.compactMap { key, value in value.map { Member(key: key, value: $0) } })
    }

    subscript(key: String) -> JSONValue? {
        guard case .object(let members) = self, let value = members.last(where: { $0.key == key })?.value, value != .null
        else { return nil }
        return value
    }

    /// The text of a string, number or word.
    var text: String? {
        switch self {
        case .string(let text), .literal(let text): text
        default: nil
        }
    }

    var array: [JSONValue]? { if case .array(let items) = self { items } else { nil } }
    var isObject: Bool { if case .object = self { true } else { false } }
    var int: Int? { double.flatMap { Int(exactly: $0) } }
    var double: Double? { text.flatMap { Double($0.trimmed) }.flatMap { $0.isFinite ? $0 : nil } }
    var bool: Bool? { text.flatMap { Bool($0.trimmed.lowercased()) } }
}

// MARK: - Writing

extension JSONValue {
    func formatted() -> String {
        var output = ""
        write(to: &output, indent: "")
        return output
    }

    private func write(to output: inout String, indent: String) {
        let inner = indent + "  "
        switch self {
        case .null: output += "null"
        case .literal(let text): output += text
        case .string(let text): output += Self.quoted(text)
        case .array(let items) where items.isEmpty: output += "[]"
        case .object(let members) where members.isEmpty: output += "{}"
        case .array(let items):
            output += "[\n"
            for (index, item) in items.enumerated() {
                output += (index == 0 ? "" : ",\n") + inner
                item.write(to: &output, indent: inner)
            }
            output += "\n\(indent)]"
        case .object(let members):
            output += "{\n"
            for (index, member) in members.enumerated() {
                output += (index == 0 ? "" : ",\n") + inner + Self.quoted(member.key) + ": "
                member.value.write(to: &output, indent: inner)
            }
            output += "\n\(indent)}"
        }
    }

    private static func quoted(_ text: String) -> String {
        var output = "\""
        for scalar in text.unicodeScalars {
            switch scalar {
            case "\"": output += "\\\""
            case "\\": output += "\\\\"
            case "\n": output += "\\n"
            case "\r": output += "\\r"
            case "\t": output += "\\t"
            case _ where scalar.value < 0x20: output += String(format: "\\u%04x", scalar.value)
            default: output.unicodeScalars.append(scalar)
            }
        }
        return output + "\""
    }
}

// MARK: - Reading

extension JSONValue {
    /// Finds the outermost JSON object, tolerating Markdown fences and prose around it.
    /// Returns nil when there is none; throws when it is malformed.
    static func extractObject(from input: String) throws(DecodeError) -> JSONValue? {
        guard let start = input.firstIndex(of: "{"), let end = input.lastIndex(of: "}"), start < end else { return nil }
        var parser = Parser(input[start...end])
        return try parser.parseDocument()
    }

    private struct Parser {
        /// Deeper nesting than any real document; stops a hostile file from exhausting the stack.
        private static let maxDepth = 100
        private static let delimiters = Set<Unicode.Scalar>(["{", "}", "[", "]", ",", ":", "\"", "/"])

        private let input: Substring.UnicodeScalarView
        private var position: Substring.UnicodeScalarView.Index

        init(_ text: Substring) {
            input = text.unicodeScalars
            position = input.startIndex
        }

        private var next: Unicode.Scalar? { position < input.endIndex ? input[position] : nil }

        mutating func parseDocument() throws(DecodeError) -> JSONValue {
            let value = try parseValue(depth: 0)
            try skipBlanks()
            guard next == nil else { throw unexpected() }
            return value
        }

        private mutating func parseValue(depth: Int) throws(DecodeError) -> JSONValue {
            guard depth < Self.maxDepth else { throw .invalid("too many nested levels") }
            try skipBlanks()
            switch next {
            case "{": return .object(try parseMembers(depth: depth))
            case "[": return .array(try parseItems(depth: depth))
            case "\"": return .string(try parseString())
            default:
                let word = parseWord()
                guard !word.isEmpty else { throw unexpected() }
                return word == "null" ? .null : .literal(word)
            }
        }

        private mutating func parseMembers(depth: Int) throws(DecodeError) -> [Member] {
            var members: [Member] = []
            advance()
            while true {
                try skipBlanks()
                if consume("}") { return members }
                let key = next == "\"" ? try parseString() : parseWord()
                guard !key.isEmpty else { throw unexpected() }
                try skipBlanks()
                guard consume(":") else { throw unexpected() }
                members.append(Member(key: key, value: try parseValue(depth: depth + 1)))
                try skipBlanks()
                guard consume(",") || next == "}" else { throw unexpected() }
            }
        }

        private mutating func parseItems(depth: Int) throws(DecodeError) -> [JSONValue] {
            var items: [JSONValue] = []
            advance()
            while true {
                try skipBlanks()
                if consume("]") { return items }
                items.append(try parseValue(depth: depth + 1))
                try skipBlanks()
                guard consume(",") || next == "]" else { throw unexpected() }
            }
        }

        private mutating func parseString() throws(DecodeError) -> String {
            var text = String.UnicodeScalarView()
            advance()
            while let scalar = next {
                advance()
                switch scalar {
                case "\"": return String(text)
                case "\\": text.append(try parseEscape())
                default: text.append(scalar)
                }
            }
            throw .invalid("a text is missing its closing quote")
        }

        private mutating func parseEscape() throws(DecodeError) -> Unicode.Scalar {
            guard let scalar = next else { throw unexpected() }
            advance()
            switch scalar {
            case "n": return "\n"
            case "r": return "\r"
            case "t": return "\t"
            case "b": return "\u{8}"
            case "f": return "\u{C}"
            case "u":
                let unit = try parseHex()
                // A character outside the basic plane is written as two escapes.
                if (0xD800..<0xDC00).contains(unit), consume("\\"), consume("u") {
                    let low = try parseHex()
                    guard (0xDC00..<0xE000).contains(low) else { return "\u{FFFD}" }
                    return Unicode.Scalar(0x10000 + (unit - 0xD800) << 10 + (low - 0xDC00)) ?? "\u{FFFD}"
                }
                return Unicode.Scalar(unit) ?? "\u{FFFD}"
            default: return scalar
            }
        }

        private mutating func parseHex() throws(DecodeError) -> UInt32 {
            var digits = ""
            while digits.count < 4, let scalar = next, scalar.properties.isASCIIHexDigit {
                digits.unicodeScalars.append(scalar)
                advance()
            }
            guard digits.count == 4, let value = UInt32(digits, radix: 16) else { throw unexpected() }
            return value
        }

        /// An unquoted run of characters, up to the next delimiter or line end.
        private mutating func parseWord() -> String {
            var word = String.UnicodeScalarView()
            while let scalar = next, !Self.delimiters.contains(scalar), scalar != "\n", scalar != "\r" {
                word.append(scalar)
                advance()
            }
            return String(word).trimmed
        }

        private mutating func skipBlanks() throws(DecodeError) {
            while let scalar = next {
                if scalar.properties.isWhitespace || scalar == "\u{FEFF}" {
                    advance()
                } else if scalar == "/" {
                    advance()
                    if consume("/") {
                        while let scalar = next, scalar != "\n" { _ = scalar; advance() }
                    } else if consume("*") {
                        while next != nil, !(consume("*") && next == "/") { if next != "*" { advance() } }
                        guard consume("/") else { throw unexpected() }
                    } else {
                        throw unexpected()
                    }
                } else {
                    return
                }
            }
        }

        private mutating func advance() { position = input.index(after: position) }

        private mutating func consume(_ scalar: Unicode.Scalar) -> Bool {
            guard next == scalar else { return false }
            advance()
            return true
        }

        private func unexpected() -> DecodeError {
            let line = input[..<position].count { $0 == "\n" } + 1
            return .invalid(next.map { "unexpected “\($0)” on line \(line)" } ?? "it stops before the end")
        }
    }
}

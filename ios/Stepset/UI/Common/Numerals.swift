import SwiftUI

/// The rounded, fixed-width digits every number read at a glance uses.
extension Font {
    static func numeral(_ size: CGFloat, weight: Font.Weight = .semibold) -> Font {
        .system(size: size, weight: weight, design: .rounded).monospacedDigit()
    }

    static func numeral(_ style: Font.TextStyle) -> Font {
        .system(style, design: .rounded, weight: .semibold).monospacedDigit()
    }
}

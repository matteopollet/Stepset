import Foundation
import Testing
@testable import Stepset

struct ProgramSessionsTests {
    private let sessions = [
        SessionPlan(name: "Push", exercises: [ExercisePlan(name: "Bench press", sets: sets(4, RepTarget(12)))]),
        SessionPlan(name: "Pull", exercises: [ExercisePlan(name: "Row", sets: sets(3, RepTarget(10)))]),
    ]
    private let ppl = ["Push", "Pull", "Legs"].map { SessionPlan(name: $0, exercises: [ExercisePlan(name: "Lift", sets: sets(1))]) }

    @Test func `a new session gets a free name and no exercises`() {
        let added = sessions.addingSession(named: " Legs ")
        #expect(added.last == SessionPlan(name: "Legs"))
        #expect(added.count == 3)
    }

    @Test func `a name already taken gets a suffix`() {
        #expect(sessions.addingSession(named: "Push").last?.name == "Push (2)")
        #expect(sessions.duplicatingSession(at: 0)[1].name == "Push (2)")
        #expect(sessions.addingSession(named: "Push (2)").duplicatingSession(at: 0)[1].name == "Push (3)")
    }

    @Test func `renaming keeps every other session untouched`() {
        #expect(sessions.renamingSession(at: 1, to: "Upper").map(\.name) == ["Push", "Upper"])
        #expect(sessions.renamingSession(at: 1, to: "Push").map(\.name) == ["Push", "Push (2)"])
    }

    @Test func `duplicating inserts the copy right after the source`() {
        let copied = sessions.duplicatingSession(at: 0)
        #expect(copied.map(\.name) == ["Push", "Push (2)", "Pull"])
        #expect(copied[1].exercises == sessions[0].exercises)
    }

    @Test func `deleting removes exactly one session`() {
        #expect(sessions.removingSession(at: 0).map(\.name) == ["Pull"])
        #expect(sessions.removingSession(at: 5) == sessions)
    }

    @Test func `the session after the last one done is suggested`() {
        #expect(nextSessionIndex(in: ppl, recentNames: ["Legs", "Pull"]) == 0)
        #expect(nextSessionIndex(in: ppl, recentNames: ["Pull", "Push"]) == 2)
    }

    @Test func `with no match the first session is suggested`() {
        #expect(nextSessionIndex(in: ppl, recentNames: []) == 0)
        #expect(nextSessionIndex(in: ppl, recentNames: ["Cardio"]) == 0)
    }

    @Test func `empty sessions are skipped in the rotation`() {
        var withEmpty = ppl
        withEmpty.insert(SessionPlan(name: "Optional"), at: 1)
        #expect(nextSessionIndex(in: withEmpty, recentNames: ["Push"]) == 2)
        #expect(nextSessionIndex(in: withEmpty, recentNames: ["Legs"]) == 0)
        #expect(nextSessionIndex(in: [SessionPlan(name: "Empty")], recentNames: []) == nil)
    }

    @Test func `the routine is the pinned program, else the last trained, else the only one`() {
        let (a, b, other) = (UUID(), UUID(), UUID())
        let programs = [(id: a, name: "PPL"), (id: b, name: "Full body")]
        func recent(_ id: UUID?, _ name: String? = nil) -> RecentProgram { RecentProgram(id: id, name: name) }
        #expect(pickRoutine(pinned: b, programs: programs, recent: [recent(a)]) == b)
        #expect(pickRoutine(pinned: nil, programs: programs, recent: [recent(nil), recent(a), recent(b)]) == a)
        #expect(pickRoutine(pinned: other, programs: programs, recent: [recent(a)]) == a)
        #expect(pickRoutine(pinned: nil, programs: [(id: other, name: "Solo")], recent: []) == other)
        #expect(pickRoutine(pinned: nil, programs: programs, recent: [recent(other)]) == nil)
        // A restored workout knows only the program's name.
        #expect(pickRoutine(pinned: nil, programs: programs, recent: [recent(nil, "full body ")]) == b)
    }
}

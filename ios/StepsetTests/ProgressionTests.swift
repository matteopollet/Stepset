import Foundation
import Testing
@testable import Stepset

struct ProgressionTests {
    struct Case: CustomTestStringConvertible {
        let testDescription: String
        var target: RepTarget? = RepTarget(10, 12)
        let last: [Int]
        var kg: Double? = 80
        var step: Double?
        var cap: Int?
        let expected: Progression

        init(
            _ description: String, target: RepTarget? = RepTarget(10, 12), last: [Int], kg: Double? = 80,
            step: Double? = nil, cap: Int? = nil, _ reps: Int, _ loadKg: Double?
        ) {
            testDescription = description
            self.target = target
            self.last = last
            self.kg = kg
            self.step = step
            self.cap = cap
            expected = Progression(reps: reps, loadKg: loadKg)
        }
    }

    @Test(arguments: [
        Case("adds a rep inside the range when the top was not reached", last: [10, 11, 11], 11, 80),
        Case("raises the load and restarts at the bottom once every set topped the range", last: [12, 12, 12], 10, 82.5),
        Case("the first set topping the range bumps even when later sets dropped inside it", last: [12, 11, 10], 10, 82.5),
        Case("a first set past the cap bumps without a perfect session", last: [13, 10, 10], 10, 82.5),
        Case("a set under the range floor blocks the bump", last: [12, 8], 12, 80),
        Case("below the range floor the load steps down and restarts at the bottom", last: [8, 8, 8], 10, 77.5),
        Case("the step-down uses the exercise's own step", last: [8, 8], step: 5, 10, 75),
        Case("under a fixed target the load steps down too", target: RepTarget(10), last: [8, 8], 10, 77.5),
        Case("bodyweight under the floor keeps pushing reps instead", last: [8, 8], kg: nil, 9, nil),
        Case("a zero step cannot step down", last: [8, 8], step: 0, 9, 80),
        Case("the step-down never goes below zero", last: [8, 8], kg: 2, 10, 0),
        Case("fixed target raises the load and keeps the rep count", target: RepTarget(10), last: [10, 10], 10, 82.5),
        Case("a custom step raises the load by exactly that much", last: [12, 12, 12], step: 1.25, 10, 81.25),
        Case("a zero step keeps progressing through reps", last: [12, 12, 12], step: 0, 13, 80),
        Case("a rep cap higher than the range keeps pushing reps", last: [12, 12], cap: 15, 13, 80),
        Case("reaching the rep cap bumps the load and restarts at the bottom", last: [15, 15], cap: 15, 10, 82.5),
        Case("a rep cap turns a fixed target into a climb", target: RepTarget(10), last: [10, 10], cap: 12, 11, 80),
        Case("amrap just asks for one more rep", target: .amrap(), last: [12, 11], 13, 80),
        Case("a missing target just asks for one more rep", target: nil, last: [12], 13, 80),
        Case("bodyweight keeps pushing reps past the range", last: [12, 12], kg: nil, 13, nil),
    ])
    func `double progression`(_ test: Case) throws {
        let next = try #require(suggestNext(
            target: test.target, lastSets: test.last.map { PastSet(reps: $0, loadKg: test.kg) },
            unit: .kg, loadStepKg: test.step, repCap: test.cap
        ))
        #expect(next.reps == test.expected.reps)
        #expect(abs((next.loadKg ?? -1) - (test.expected.loadKg ?? -1)) < 0.001)
    }

    private func last(_ reps: Int..., kg: Double = 80) -> [PastSet] { reps.map { PastSet(reps: $0, loadKg: kg) } }

    @Test func `pounds bump by five`() throws {
        let load = try #require(suggestNext(target: RepTarget(10, 12), lastSets: last(12, 12), unit: .lb)?.loadKg)
        // 176.4 lb + 5 lb -> 181 lb, stored back in kg.
        #expect(abs(WeightUnit.lb.fromKg(load) - 181) < 0.5)
    }

    @Test func `a custom step is applied in pounds too`() throws {
        let step = WeightUnit.lb.toKg(2)
        let load = try #require(suggestNext(target: RepTarget(10, 12), lastSets: last(12, 12), unit: .lb, loadStepKg: step)?.loadKg)
        #expect(abs(WeightUnit.lb.fromKg(load) - 178.4) < 0.1)
    }

    @Test func `no history means no suggestion`() {
        #expect(suggestNext(target: RepTarget(10, 12), lastSets: [], unit: .kg) == nil)
    }

    @Test func `strength gained on the usual machine carries over in whole steps from the range floor`() throws {
        // 86 × 10 weeks ago here; +6 % since on the usual machine calls for about 91.2 kg × 10.
        let next = try #require(suggestNext(
            target: RepTarget(10, 12), lastSets: last(10, 10, kg: 86), unit: .kg, loadStepKg: 2.5, carriedGain: 0.06
        ))
        #expect(next.reps == 10)
        #expect(abs((next.loadKg ?? 0) - 91) < 0.001)
        #expect(next.carriedGain == 0.06)
    }

    @Test(arguments: [(2.5, 0.01), (0, 0.06)])
    func `a carried gain under one step keeps the plain double progression`(step: Double, gain: Double) {
        let next = suggestNext(target: RepTarget(10, 12), lastSets: last(10, 10, kg: 86), unit: .kg, loadStepKg: step, carriedGain: gain)
        #expect(next == Progression(reps: 11, loadKg: 86))
    }

    @Test func `only gains carry over, capped`() {
        #expect(abs(carriedGain(before: PastSet(reps: 13, loadKg: 27.5), latest: PastSet(reps: 12, loadKg: 30)) - 0.0655) < 0.001)
        #expect(carriedGain(before: PastSet(reps: 12, loadKg: 30), latest: PastSet(reps: 13, loadKg: 27.5)) == 0)
        #expect(carriedGain(before: PastSet(reps: 10, loadKg: 20), latest: PastSet(reps: 10, loadKg: 40)) == maxCarriedGain)
        #expect(carriedGain(before: nil, latest: PastSet(reps: 10, loadKg: 40)) == 0)
    }
}

import Foundation

// Pure transitions of a `WorkoutState`. The plan is a proposal: every deviation a lifter makes
// in the gym (different reps or load, fewer or extra sets, another order, a swapped or added
// exercise, an undo) is a first-class transition here.

extension WorkoutState {
    static let maxExtendedSets = 4
    static let forgottenAfter: TimeInterval = 15 * 60
    private static let setSeconds = 40

    static func start(programName: String?, session: SessionPlan, defaultRestSeconds: Int, now: Date) -> WorkoutState {
        let runs = session.exercises.enumerated().map { index, plan in
            ExerciseRun(
                id: index + 1,
                name: plan.name,
                planned: plan.sets,
                targetSets: plan.sets.count,
                restSeconds: plan.restSeconds ?? defaultRestSeconds,
                notes: plan.notes,
                instructions: plan.instructions,
                loadStepKg: plan.loadStepKg,
                repCap: plan.repCap
            )
        }
        var state = WorkoutState(
            programName: programName,
            sessionName: session.name,
            startedAt: now,
            exercises: runs,
            currentID: runs.first?.id,
            lastID: runs.count
        )
        for (index, plan) in session.exercises.enumerated() where plan.alternateWithNext && index + 1 < runs.count {
            state = state.pairing(runs[index].id, with: runs[index + 1].id)
        }
        return state
    }

    /// Logs the current draft and starts the rest timer; a superset moves to its partner.
    func completingSet(at now: Date) -> WorkoutState {
        guard var run = current else { return self }
        let draft = run.nextDraft
        var next = self
        next.lastID += 1
        run.logged.append(LoggedSet(
            id: next.lastID, reps: draft.reps, loadKg: draft.loadKg, rir: draft.rir, type: draft.type, completedAt: now
        ))
        run.draft = nil
        if run.remainingSets == 0 { run.status = .done }
        next.replace(run)

        if let partner = run.pairedWith.flatMap(next.exercise), partner.status == .pending {
            next.currentID = partner.id
        } else if run.status == .done {
            next.currentID = next.upNext?.id
        }
        next.rest = next.currentID == nil
            ? nil
            : Rest(exerciseID: run.id, setID: next.lastID, startedAt: now, durationSeconds: run.restSeconds)
        return next
    }

    /// Edits the values proposed for the next set. A nil load means bodyweight.
    func updatingDraft(reps: Int, loadKg: Double?, applyLoadToRemaining: Bool = false) -> WorkoutState {
        guard var run = current else { return self }
        var draft = run.nextDraft
        draft.reps = reps
        draft.loadKg = loadKg
        if applyLoadToRemaining {
            for index in run.planned.indices where index >= run.logged.count { run.planned[index].loadKg = loadKg }
        }
        run.draft = draft
        return replacing(run)
    }

    /// Corrects a set that was already logged, during the rest or later from the history.
    func editingSet(_ setID: Int, of exerciseID: Int, reps: Int, loadKg: Double?) -> WorkoutState {
        updating(exerciseID) { run in
            guard let index = run.logged.firstIndex(where: { $0.id == setID }) else { return }
            run.logged[index].reps = reps
            run.logged[index].loadKg = loadKg
        }
    }

    /// Adds a set that was lifted but never logged; it takes the time of the exercise's last set.
    func addingLoggedSet(to exerciseID: Int, reps: Int, loadKg: Double?) -> WorkoutState {
        guard exercise(exerciseID) != nil else { return self }
        var next = self
        next.lastID += 1
        return next.updating(exerciseID) { run in
            let last = run.logged.last
            run.logged.append(LoggedSet(
                id: next.lastID, reps: reps, loadKg: loadKg, type: last?.type ?? .normal, completedAt: last?.completedAt ?? startedAt
            ))
            run.targetSets = max(run.targetSets, run.logged.count)
        }
    }

    /// Removes a logged set. The exercise reopens if it no longer reaches its target.
    func deletingSet(_ setID: Int, of exerciseID: Int) -> WorkoutState {
        var next = updating(exerciseID) { run in
            run.logged.removeAll { $0.id == setID }
            if run.logged.count < run.targetSets { run.status = .pending }
            run.draft = nil
        }
        if next.rest?.setID == setID { next.rest = nil }
        next.currentID = currentID ?? exerciseID
        return next
    }

    func addingSet(to exerciseID: Int) -> WorkoutState {
        var next = updating(exerciseID) { run in
            run.targetSets += 1
            run.status = .pending
        }
        next.currentID = currentID ?? exerciseID
        return next
    }

    /// Ends an exercise now, whatever the plan said (e.g. three sets instead of four).
    func finishingExercise(_ exerciseID: Int) -> WorkoutState {
        var next = updating(exerciseID) { run in
            run.targetSets = run.logged.count
            run.status = run.logged.isEmpty ? .skipped : .done
            run.draft = nil
        }
        if currentID == exerciseID { next.currentID = next.upNext?.id }
        return next
    }

    /// Makes any exercise the current one, reopening it if it was already finished.
    func selectingExercise(_ exerciseID: Int) -> WorkoutState {
        var next = updating(exerciseID) { run in
            guard run.status != .pending else { return }
            run.status = .pending
            run.targetSets = max(run.targetSets, run.logged.count + 1)
        }
        next.currentID = exerciseID
        return next
    }

    /// Alternates two exercises set by set, ending any pairing either had.
    func pairing(_ first: Int, with second: Int) -> WorkoutState {
        unpairing(first).unpairing(second)
            .updating(first) { $0.pairedWith = second }
            .updating(second) { $0.pairedWith = first }
    }

    func unpairing(_ exerciseID: Int) -> WorkoutState {
        var next = self
        for index in exercises.indices where exercises[index].id == exerciseID || exercises[index].pairedWith == exerciseID {
            next.exercises[index].pairedWith = nil
        }
        return next
    }

    /// Replaces an exercise by another one (machine taken…). Planned loads and cues no longer apply.
    func swappingExercise(_ exerciseID: Int, for newName: String) -> WorkoutState {
        updating(exerciseID) { run in
            run.replacedName = run.replacedName ?? run.name
            run.name = newName.trimmed
            for index in run.planned.indices { run.planned[index].loadKg = nil }
            run.instructions = nil
            run.loadStepKg = nil
            run.repCap = nil
            run.machine = nil
            run.draft = nil
        }
    }

    /// Files an exercise under another machine (nil: the usual one), with every set already
    /// logged on it. Exercises not started yet follow when history knows them on that machine
    /// too, since they are likely in the same gym.
    func settingMachine(_ machine: String?, for exerciseID: Int, knownHistoryNames: [String] = []) -> WorkoutState {
        let known = Set(knownHistoryNames.map(exerciseKey))
        let target = machine?.trimmed.nonEmpty
        var next = self
        for (index, run) in exercises.enumerated() {
            let follows = run.id != exerciseID && run.logged.isEmpty && run.status == .pending
                && (target == nil || known.contains(exerciseKey(machineName(run.name, target))))
            guard run.id == exerciseID || follows else { continue }
            next.exercises[index].machine = target
            // The draft was seeded from the old machine's history: drop it so the new one's applies.
            next.exercises[index].draft = nil
        }
        return next
    }

    /// Adds an exercise that was not in the plan, right after the current one.
    func addingExercise(named name: String, sets: Int, reps: RepTarget?, restSeconds: Int) -> WorkoutState {
        var next = self
        next.lastID += 1
        let run = ExerciseRun(
            id: next.lastID,
            name: name.trimmed,
            planned: Array(repeating: SetPlan(reps: reps), count: max(1, sets)),
            targetSets: max(1, sets),
            restSeconds: restSeconds
        )
        let anchor = exercises.firstIndex { $0.id == currentID } ?? -1
        next.exercises.insert(run, at: anchor + 1)
        next.currentID = currentID ?? run.id
        return next
    }

    /// Spends about `extraSeconds` of spare time on extra sets. The gain per set shrinks as sets
    /// add up, so each set goes to the pending exercise with the fewest sets, the program's order
    /// breaking ties; one that no longer fits the time left yields to a cheaper one.
    func extended(by extraSeconds: Int) -> WorkoutState {
        var budget = extraSeconds
        var next = self
        while true {
            let candidates = next.exercises.indices.filter { index in
                let run = next.exercises[index]
                return run.status == .pending && run.targetSets < Self.maxExtendedSets
                    && run.restSeconds + Self.setSeconds <= budget
            }
            guard let pick = candidates.min(by: {
                (next.exercises[$0].targetSets, $0) < (next.exercises[$1].targetSets, $1)
            }) else { return next }
            budget -= next.exercises[pick].restSeconds + Self.setSeconds
            next.exercises[pick].targetSets += 1
        }
    }

    func skippingRest() -> WorkoutState {
        var next = self
        next.rest = nil
        return next
    }

    func adjustingRest(by seconds: Int) -> WorkoutState {
        var next = self
        if let rest { next.rest?.durationSeconds = max(0, rest.durationSeconds + seconds) }
        return next
    }

    /// Freezes the workout. A session finished long after its last set was forgotten, not
    /// trained: it ends `forgottenAfter` that set so durations and stats stay true.
    func finishing(at now: Date) -> WorkoutState {
        var next = self
        let lastSet = loggedSets.map(\.completedAt).max()
        next.finishedAt = lastSet.map { min(now, $0.addingTimeInterval(Self.forgottenAfter)) } ?? now
        next.rest = nil
        return next
    }

    // MARK: Helpers

    private mutating func replace(_ run: ExerciseRun) {
        guard let index = exercises.firstIndex(where: { $0.id == run.id }) else { return }
        exercises[index] = run
    }

    private func replacing(_ run: ExerciseRun) -> WorkoutState {
        var next = self
        next.replace(run)
        return next
    }

    private func updating(_ id: Int, _ change: (inout ExerciseRun) -> Void) -> WorkoutState {
        guard var run = exercise(id) else { return self }
        change(&run)
        return replacing(run)
    }
}

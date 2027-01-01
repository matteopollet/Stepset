import SwiftData
import SwiftUI

/// Home: what to train now, then the programs.
struct ProgramsView: View {
    @Environment(\.modelContext) private var context
    @Environment(WorkoutController.self) private var workout
    @Environment(Router.self) private var router
    @AppStorage(Preferences.routineProgram) private var pinnedRoutine: String?
    @Query(sort: \ProgramRecord.updatedAt, order: .reverse) private var programs: [ProgramRecord]
    @Query(filter: #Predicate<WorkoutRecord> { $0.finishedAt != nil }, sort: \.finishedAt, order: .reverse)
    private var history: [WorkoutRecord]

    var body: some View {
        @Bindable var router = router
        NavigationStack(path: $router.programsPath) {
            Group {
                if programs.isEmpty { emptyState } else { list }
            }
            .navigationTitle(.navPrograms)
            .navigationDestination(for: ProgramRecord.self) { ProgramDetailView(record: $0) }
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Button(.actionImport, systemImage: "plus") { router.importRequest = .new }
                        .accessibilityIdentifier("add-program")
                }
            }
        }
    }

    private var list: some View {
        List {
            Section {
                if let next { NextSessionCard(program: next.program, session: next.session) }
                freeSessionButton
                    .buttonStyle(.bordered)
                    .frame(maxWidth: .infinity)
            }
            .listRowInsets(.init())
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
            Section(.programsMine) {
                ForEach(programs) { record in
                    NavigationLink(value: record) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(record.name).font(.headline)
                            Text(record.program.sessions.map(\.name).dotted)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                        }
                    }
                }
            }
        }
        .listSectionSpacing(.compact)
    }

    /// Training first: no program is needed to start, adding one is the second step.
    private var emptyState: some View {
        ContentUnavailableView {
            Label(.programsEmptyTitle, systemImage: "dumbbell")
        } description: {
            Text(.programsEmptyBody)
        } actions: {
            VStack(spacing: 12) {
                freeSessionButton.buttonStyle(.borderedProminent)
                Button(.actionImport, systemImage: "plus") { router.importRequest = .new }.buttonStyle(.bordered)
                Button(.actionTryExample) {
                    let french = Locale.current.language.languageCode == .french
                    router.programsPath = [context.saveProgram(ExamplePrograms.pushPullLegs(french: french))]
                }
                .accessibilityIdentifier("try-example")
            }
            .controlSize(.large)
        }
    }

    private var freeSessionButton: some View {
        Button {
            router.start(SessionPlan(name: String(localized: .freeSession)), of: nil, with: workout)
        } label: {
            Label(.freeSessionStart, systemImage: "play.fill").frame(maxWidth: .infinity)
        }
        .controlSize(.large)
        .accessibilityIdentifier("free-session")
    }

    /// The routine's next session; nothing while a workout is running.
    private var next: (program: ProgramRecord, session: SessionPlan)? {
        guard workout.state == nil else { return nil }
        return nextSession(programs: programs, history: history, pinned: pinnedRoutine.flatMap(UUID.init))
    }
}

/// What to lift today, the program it belongs to, and one button that starts it.
private struct NextSessionCard: View {
    @Environment(WorkoutController.self) private var workout
    @Environment(Router.self) private var router

    let program: ProgramRecord
    let session: SessionPlan

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Button { router.programsPath = [program] } label: {
                VStack(alignment: .leading, spacing: 4) {
                    Text(.nextSessionLabel).font(.subheadline.weight(.semibold)).foregroundStyle(.tint)
                    Text(session.name).font(.title.weight(.bold))
                    Text([program.name, String(localized: .exercisesCount(session.exercises.count))].dotted)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            Button {
                router.start(session, of: program, with: workout)
            } label: {
                // Not a `Label`: a list would tint its icon, blue on blue.
                HStack {
                    Image(systemName: "play.fill")
                    Text(.actionStart)
                }
                .font(.headline)
                .frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .accessibilityIdentifier("start-next")
        }
        .padding(20)
        .background(.tint.opacity(0.14), in: .rect(cornerRadius: 28))
        .padding(.bottom, 12)
    }
}

import SwiftData
import SwiftUI

struct HistoryView: View {
    @Environment(Router.self) private var router
    @Query(filter: #Predicate<WorkoutRecord> { $0.finishedAt != nil }, sort: \.startedAt, order: .reverse)
    private var workouts: [WorkoutRecord]

    @State private var isSelecting = false
    @State private var selection: Set<WorkoutRecord> = []
    @State private var isSharing = false

    private struct Month: Identifiable {
        let id: Date
        var workouts: [WorkoutRecord]
    }

    private var months: [Month] {
        let calendar = Calendar.current
        return Dictionary(grouping: workouts) { calendar.dateInterval(of: .month, for: $0.startedAt)?.start ?? $0.startedAt }
            .map { Month(id: $0, workouts: $1) }
            .sorted { $0.id > $1.id }
    }

    var body: some View {
        @Bindable var router = router
        NavigationStack(path: $router.historyPath) {
            List {
                ForEach(months) { month in
                    Section {
                        ForEach(month.workouts) { workout in
                            row(workout)
                        }
                    } header: {
                        Text(month.id.formatted(.dateTime.month(.wide).year()).localizedCapitalized)
                    }
                }
            }
            .overlay {
                if workouts.isEmpty {
                    ContentUnavailableView(
                        .historyEmptyTitle, systemImage: "clock.arrow.circlepath", description: Text(.historyEmptyBody)
                    )
                }
            }
            .navigationTitle(isSelecting && !selection.isEmpty ? .historySelected(selection.count) : .navHistory)
            .navigationDestination(for: WorkoutRecord.self) { WorkoutDetailView(record: $0) }
            .toolbar { toolbar }
            .sheet(isPresented: $isSharing) { HistoryExportSheet(workouts: workouts) }
        }
    }

    /// Not the list's own selection: it takes over the taps meant for the links.
    @ViewBuilder
    private func row(_ workout: WorkoutRecord) -> some View {
        if isSelecting {
            let isSelected = selection.contains(workout)
            Button {
                selection.formSymmetricDifference([workout])
            } label: {
                HStack(spacing: 12) {
                    Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                        .font(.title3)
                        .foregroundStyle(isSelected ? AnyShapeStyle(.tint) : AnyShapeStyle(.tertiary))
                        .accessibilityHidden(true)
                    WorkoutRow(workout: workout)
                    Spacer(minLength: 0)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(isSelected ? .isSelected : [])
        } else {
            NavigationLink(value: workout) { WorkoutRow(workout: workout) }
        }
    }

    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        if isSelecting {
            ToolbarItem(placement: .cancellationAction) {
                ShareLink(file: .history(workouts.filter(selection.contains))) {
                    Label(.shareHistory, systemImage: "square.and.arrow.up")
                }
                .disabled(selection.isEmpty)
            }
            ToolbarItem(placement: .confirmationAction) {
                Button(.actionDone) { setSelecting(false) }
            }
        } else if !workouts.isEmpty {
            ToolbarItemGroup(placement: .primaryAction) {
                Button(.actionSelect) { setSelecting(true) }
                Button(.shareHistory, systemImage: "square.and.arrow.up") { isSharing = true }
            }
        }
    }

    private func setSelecting(_ isOn: Bool) {
        selection = []
        withAnimation { isSelecting = isOn }
    }
}

private struct WorkoutRow: View {
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg
    let workout: WorkoutRecord

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(workout.startedAt.formatted(.dateTime.weekday(.wide).day().month())).font(.footnote).foregroundStyle(.secondary)
            Text([workout.sessionName, workout.programName].compactMap(\.self).dotted).font(.headline)
            Text([
                formatDuration(workout.duration),
                formatVolume(workout.volumeKg, unit),
                String(localized: .setsCount(workout.setCount)),
            ].dotted)
            .font(.subheadline)
            .foregroundStyle(.secondary)
        }
    }
}

/// How much history to share: everything, the last workouts, or since a date. Picking them one
/// by one is the list's own selection mode.
private struct HistoryExportSheet: View {
    private enum Range: Hashable { case all, last, since }

    let workouts: [WorkoutRecord]

    @State private var range = Range.all
    @State private var count = 10
    @State private var since = Calendar.current.date(byAdding: .month, value: -1, to: .now) ?? .now

    private var picked: [WorkoutRecord] {
        switch range {
        case .all: workouts
        case .last: Array(workouts.prefix(count))
        case .since: workouts.filter { $0.startedAt >= Calendar.current.startOfDay(for: since) }
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                Picker(.exportRange, selection: $range) {
                    Text(.exportAll).tag(Range.all)
                    Text(.exportLast).tag(Range.last)
                    Text(.exportSince).tag(Range.since)
                }
                .pickerStyle(.inline)
                switch range {
                case .all: EmptyView()
                case .last: CountStepper(.exportCountLabel, value: $count, in: 1...max(1, workouts.count))
                case .since: DatePicker(.exportSince, selection: $since, in: ...Date.now, displayedComponents: .date)
                }
                Section {
                    ShareLink(file: .history(picked)) {
                        Label(.actionExport, systemImage: "square.and.arrow.up")
                    }
                    .disabled(picked.isEmpty)
                } footer: {
                    Text(.sessionsCount(picked.count))
                }
            }
            .navigationTitle(.shareHistory)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseButton() }
        }
        .onAppear { count = min(count, max(1, workouts.count)) }
        .presentationDetents([.medium, .large])
    }
}

import Foundation

enum ExamplePrograms {
    /// A small Push / Pull / Legs program, offered in the empty state.
    static func pushPullLegs(french: Bool) -> Program {
        func tr(_ english: String, _ localized: String) -> String { french ? localized : english }
        func sets(_ count: Int, _ reps: RepTarget, _ loadKg: Double?, rir: Int = 2) -> [SetPlan] {
            Array(repeating: SetPlan(reps: reps, loadKg: loadKg, rir: rir), count: count)
        }
        return Program(
            name: "Push Pull Legs",
            sessions: [
                SessionPlan(name: "Push", exercises: [
                    ExercisePlan(
                        name: tr("Bench press", "Développé couché"),
                        sets: [SetPlan(reps: RepTarget(10), loadKg: 40, type: .warmup)] + sets(4, RepTarget(12), 80),
                        restSeconds: 150,
                        instructions: tr(
                            "Shoulder blades tucked, feet flat on the floor\nLower the bar to mid-chest\nPress up and slightly back",
                            "Omoplates serrées, pieds à plat au sol\nDescends la barre vers le milieu des pectoraux\nPousse vers le haut et légèrement en arrière"
                        ),
                        loadStepKg: 2.5
                    ),
                    ExercisePlan(
                        name: tr("Incline dumbbell press", "Développé incliné haltères"),
                        sets: sets(3, RepTarget(8, 10), 30),
                        restSeconds: 120,
                        instructions: tr(
                            "Elbows about 45° from your torso\nLower to the top of the chest\nPress without clashing the dumbbells",
                            "Coudes à environ 45° du buste\nDescends vers le haut des pectoraux\nPousse sans entrechoquer les haltères"
                        ),
                        loadStepKg: 2
                    ),
                    ExercisePlan(
                        name: tr("Lateral raise", "Élévations latérales"),
                        sets: sets(3, RepTarget(12, 15), 10),
                        restSeconds: 60,
                        instructions: tr(
                            "Elbows slightly bent\nRaise to shoulder height, no higher\nLower slowly",
                            "Coudes légèrement fléchis\nMonte jusqu'à la hauteur des épaules\nRedescends lentement"
                        ),
                        loadStepKg: 1,
                        repCap: 18
                    ),
                    ExercisePlan(
                        name: tr("Triceps pushdown", "Extension triceps poulie"),
                        sets: sets(3, RepTarget(12), 25),
                        restSeconds: 60,
                        instructions: tr(
                            "Elbows pinned to your sides\nExtend fully\nControl the way up",
                            "Coudes collés au buste\nExtension complète en bas\nContrôle la remontée"
                        ),
                        loadStepKg: 2.5
                    ),
                ]),
                SessionPlan(name: "Pull", exercises: [
                    ExercisePlan(
                        name: tr("Pull-up", "Traction"),
                        sets: sets(4, RepTarget(6, 8), nil),
                        restSeconds: 150,
                        instructions: tr(
                            "Full hang at the bottom\nPull your chest to the bar\nLower under control",
                            "Bras tendus en bas\nMonte la poitrine vers la barre\nRedescends en contrôle"
                        ),
                        loadStepKg: 0
                    ),
                    ExercisePlan(
                        name: tr("Barbell row", "Rowing barre"),
                        sets: sets(3, RepTarget(8, 10), 70),
                        restSeconds: 120,
                        instructions: tr(
                            "Torso hinged about 45°, flat back\nRow the bar to your lower ribs\nNo jerking",
                            "Buste penché à environ 45°, dos plat\nTire la barre vers le bas des côtes\nPas d'à-coups"
                        ),
                        loadStepKg: 2.5
                    ),
                    ExercisePlan(
                        name: "Face pull",
                        sets: sets(3, RepTarget(15), 20),
                        restSeconds: 60,
                        instructions: tr(
                            "Pull toward your forehead\nElbows high, rotate outward\nSqueeze at the end",
                            "Tire vers le front\nCoudes hauts, rotation externe\nSerre en fin de mouvement"
                        ),
                        loadStepKg: 1.25,
                        repCap: 20
                    ),
                    ExercisePlan(
                        name: tr("Hammer curl", "Curl marteau"),
                        sets: sets(3, RepTarget(10, 12), 14),
                        restSeconds: 60,
                        instructions: tr(
                            "Neutral grip, thumbs up\nNo swinging\nFull range of motion",
                            "Prise neutre, pouces vers le haut\nPas d'élan\nAmplitude complète"
                        ),
                        loadStepKg: 1
                    ),
                ]),
                SessionPlan(name: tr("Legs", "Jambes"), exercises: [
                    ExercisePlan(
                        name: tr("Back squat", "Squat"),
                        sets: sets(4, RepTarget(6, 8), 100),
                        restSeconds: 180,
                        instructions: tr(
                            "Big breath, brace your core\nBreak hips and knees together\nHips below knees at the bottom",
                            "Grande inspiration, gaine ton buste\nDescends hanches et genoux ensemble\nHanches sous les genoux en bas"
                        ),
                        loadStepKg: 2.5
                    ),
                    ExercisePlan(
                        name: tr("Romanian deadlift", "Soulevé de terre roumain"),
                        sets: sets(3, RepTarget(10), 80),
                        restSeconds: 120,
                        instructions: tr(
                            "Soft knees, push your hips back\nBar slides along your thighs\nFlat back, feel the hamstrings",
                            "Genoux souples, hanches vers l'arrière\nLa barre glisse le long des cuisses\nDos plat, sens les ischios"
                        ),
                        loadStepKg: 2.5
                    ),
                    ExercisePlan(
                        name: tr("Leg press", "Presse à cuisses"),
                        sets: sets(3, RepTarget(12), 160),
                        restSeconds: 90,
                        instructions: tr(
                            "Feet mid-platform, hip-width\nKnees track over your toes\nDon't lock out at the top",
                            "Pieds au milieu de la plateforme\nGenoux dans l'axe des pieds\nNe verrouille pas en haut"
                        ),
                        loadStepKg: 5
                    ),
                    ExercisePlan(
                        name: tr("Standing calf raise", "Mollets debout"),
                        sets: sets(4, RepTarget(15), 60, rir: 1),
                        restSeconds: 60,
                        instructions: tr(
                            "Full stretch at the bottom\nPause one second at the top\nStraight up, no bouncing",
                            "Étirement complet en bas\nPause d'une seconde en haut\nMonte droit, sans rebond"
                        ),
                        loadStepKg: 2.5
                    ),
                ]),
            ]
        )
    }

    /// A tiny program shown inside the AI prompt: it demonstrates every notation.
    static let promptExample = ProgramCodec.encode(Program(
        name: "Upper / Lower",
        sessions: [
            SessionPlan(name: "Upper", exercises: [
                ExercisePlan(
                    name: "Bench press",
                    sets: [SetPlan(reps: RepTarget(10), loadKg: 40, type: .warmup)]
                        + Array(repeating: SetPlan(reps: RepTarget(6, 8), loadKg: 80, rir: 2), count: 3),
                    restSeconds: 150,
                    loadStepKg: 2.5,
                    alternateWithNext: true
                ),
                ExercisePlan(
                    name: "Pull-up",
                    sets: Array(repeating: SetPlan(reps: .amrap()), count: 3),
                    restSeconds: 120,
                    loadStepKg: 0
                ),
            ]),
            SessionPlan(name: "Lower", exercises: [
                ExercisePlan(
                    name: "Squat",
                    sets: Array(repeating: SetPlan(reps: RepTarget(5), loadKg: 100, rir: 2), count: 4),
                    restSeconds: 180,
                    notes: "Pause at the bottom",
                    instructions: "Big breath, brace your core\nBreak hips and knees together\nHips below knees at the bottom",
                    loadStepKg: 2.5,
                    repCap: 8
                ),
            ]),
        ]
    ))
}

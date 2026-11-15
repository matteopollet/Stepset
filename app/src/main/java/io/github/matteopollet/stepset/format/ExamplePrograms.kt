package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.Program
import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.SetType

/** A small Push / Pull / Legs program, used for the empty state and in the AI prompt. */
object ExamplePrograms {

    fun pushPullLegs(french: Boolean): Program {
        fun name(en: String, fr: String) = if (french) fr else en
        fun sets(count: Int, reps: RepTarget, load: Double?, rir: Int? = 2) =
            List(count) { SetPlan(reps = reps, loadKg = load, rir = rir) }

        return Program(
            name = name("Push Pull Legs", "Push Pull Legs"),
            sessions = listOf(
                SessionPlan(
                    name = "Push",
                    exercises = listOf(
                        ExercisePlan(
                            name = name("Bench press", "Développé couché"),
                            sets = listOf(SetPlan(RepTarget(10), 40.0, type = SetType.Warmup)) +
                                sets(4, RepTarget(12), 80.0),
                            restSeconds = 150,
                            loadStepKg = 2.5,
                            instructions = name(
                                "Shoulder blades tucked, feet flat on the floor\nLower the bar to mid-chest\nPress up and slightly back",
                                "Omoplates serrées, pieds à plat au sol\nDescends la barre vers le milieu des pectoraux\nPousse vers le haut et légèrement en arrière",
                            ),
                        ),
                        ExercisePlan(
                            name("Incline dumbbell press", "Développé incliné haltères"),
                            sets(3, RepTarget(8, 10), 30.0),
                            120,
                            loadStepKg = 2.0,
                            instructions = name(
                                "Elbows about 45° from your torso\nLower to the top of the chest\nPress without clashing the dumbbells",
                                "Coudes à environ 45° du buste\nDescends vers le haut des pectoraux\nPousse sans entrechoquer les haltères",
                            ),
                        ),
                        ExercisePlan(
                            name("Lateral raise", "Élévations latérales"),
                            sets(3, RepTarget(12, 15), 10.0),
                            60,
                            loadStepKg = 1.0,
                            repCap = 18,
                            instructions = name(
                                "Elbows slightly bent\nRaise to shoulder height, no higher\nLower slowly",
                                "Coudes légèrement fléchis\nMonte jusqu'à la hauteur des épaules\nRedescends lentement",
                            ),
                        ),
                        ExercisePlan(
                            name("Triceps pushdown", "Extension triceps poulie"),
                            sets(3, RepTarget(12), 25.0),
                            60,
                            loadStepKg = 2.5,
                            instructions = name(
                                "Elbows pinned to your sides\nExtend fully\nControl the way up",
                                "Coudes collés au buste\nExtension complète en bas\nContrôle la remontée",
                            ),
                        ),
                    ),
                ),
                SessionPlan(
                    name = "Pull",
                    exercises = listOf(
                        ExercisePlan(
                            name("Pull-up", "Traction"),
                            sets(4, RepTarget(6, 8), null),
                            150,
                            loadStepKg = 0.0,
                            instructions = name(
                                "Full hang at the bottom\nPull your chest to the bar\nLower under control",
                                "Bras tendus en bas\nMonte la poitrine vers la barre\nRedescends en contrôle",
                            ),
                        ),
                        ExercisePlan(
                            name("Barbell row", "Rowing barre"),
                            sets(3, RepTarget(8, 10), 70.0),
                            120,
                            loadStepKg = 2.5,
                            instructions = name(
                                "Torso hinged about 45°, flat back\nRow the bar to your lower ribs\nNo jerking",
                                "Buste penché à environ 45°, dos plat\nTire la barre vers le bas des côtes\nPas d'à-coups",
                            ),
                        ),
                        ExercisePlan(
                            name("Face pull", "Face pull"),
                            sets(3, RepTarget(15), 20.0),
                            60,
                            loadStepKg = 1.25,
                            repCap = 20,
                            instructions = name(
                                "Pull toward your forehead\nElbows high, rotate outward\nSqueeze at the end",
                                "Tire vers le front\nCoudes hauts, rotation externe\nSerre en fin de mouvement",
                            ),
                        ),
                        ExercisePlan(
                            name("Hammer curl", "Curl marteau"),
                            sets(3, RepTarget(10, 12), 14.0),
                            60,
                            loadStepKg = 1.0,
                            instructions = name(
                                "Neutral grip, thumbs up\nNo swinging\nFull range of motion",
                                "Prise neutre, pouces vers le haut\nPas d'élan\nAmplitude complète",
                            ),
                        ),
                    ),
                ),
                SessionPlan(
                    name = name("Legs", "Jambes"),
                    exercises = listOf(
                        ExercisePlan(
                            name("Back squat", "Squat"),
                            sets(4, RepTarget(6, 8), 100.0),
                            180,
                            loadStepKg = 2.5,
                            instructions = name(
                                "Big breath, brace your core\nBreak hips and knees together\nHips below knees at the bottom",
                                "Grande inspiration, gaine ton buste\nDescends hanches et genoux ensemble\nHanches sous les genoux en bas",
                            ),
                        ),
                        ExercisePlan(
                            name("Romanian deadlift", "Soulevé de terre roumain"),
                            sets(3, RepTarget(10), 80.0),
                            120,
                            loadStepKg = 2.5,
                            instructions = name(
                                "Soft knees, push your hips back\nBar slides along your thighs\nFlat back, feel the hamstrings",
                                "Genoux souples, hanches vers l'arrière\nLa barre glisse le long des cuisses\nDos plat, sens les ischios",
                            ),
                        ),
                        ExercisePlan(
                            name("Leg press", "Presse à cuisses"),
                            sets(3, RepTarget(12), 160.0),
                            90,
                            loadStepKg = 5.0,
                            instructions = name(
                                "Feet mid-platform, hip-width\nKnees track over your toes\nDon't lock out at the top",
                                "Pieds au milieu de la plateforme\nGenoux dans l'axe des pieds\nNe verrouille pas en haut",
                            ),
                        ),
                        ExercisePlan(
                            name("Standing calf raise", "Mollets debout"),
                            sets(4, RepTarget(15), 60.0, rir = 1),
                            60,
                            loadStepKg = 2.5,
                            instructions = name(
                                "Full stretch at the bottom\nPause one second at the top\nStraight up, no bouncing",
                                "Étirement complet en bas\nPause d'une seconde en haut\nMonte droit, sans rebond",
                            ),
                        ),
                    ),
                ),
            ),
        )
    }

    /** A tiny program shown inside the AI prompt: it demonstrates every notation. */
    fun promptExample(): String = ProgramCodec.encode(
        Program(
            name = "Upper / Lower",
            sessions = listOf(
                SessionPlan(
                    name = "Upper",
                    exercises = listOf(
                        ExercisePlan(
                            name = "Bench press",
                            sets = listOf(SetPlan(RepTarget(10), 40.0, type = SetType.Warmup)) +
                                List(3) { SetPlan(RepTarget(6, 8), 80.0, rir = 2) },
                            restSeconds = 150,
                            loadStepKg = 2.5,
                            alternateWithNext = true,
                        ),
                        ExercisePlan(
                            "Pull-up",
                            List(3) { SetPlan(RepTarget.amrap()) },
                            restSeconds = 120,
                            loadStepKg = 0.0,
                        ),
                    ),
                ),
                SessionPlan(
                    name = "Lower",
                    exercises = listOf(
                        ExercisePlan(
                            "Squat",
                            List(4) { SetPlan(RepTarget(5), 100.0, rir = 2) },
                            restSeconds = 180,
                            loadStepKg = 2.5,
                            repCap = 8,
                            notes = "Pause at the bottom",
                            instructions = "Big breath, brace your core\nBreak hips and knees together\nHips below knees at the bottom",
                        ),
                    ),
                ),
            ),
        ),
    )
}

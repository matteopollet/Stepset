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
                        ),
                        ExercisePlan(name("Incline dumbbell press", "Développé incliné haltères"), sets(3, RepTarget(8, 10), 30.0), 120),
                        ExercisePlan(name("Lateral raise", "Élévations latérales"), sets(3, RepTarget(12, 15), 10.0), 60),
                        ExercisePlan(name("Triceps pushdown", "Extension triceps poulie"), sets(3, RepTarget(12), 25.0), 60),
                    ),
                ),
                SessionPlan(
                    name = "Pull",
                    exercises = listOf(
                        ExercisePlan(name("Pull-up", "Traction"), sets(4, RepTarget(6, 8), null), 150),
                        ExercisePlan(name("Barbell row", "Rowing barre"), sets(3, RepTarget(8, 10), 70.0), 120),
                        ExercisePlan(name("Face pull", "Face pull"), sets(3, RepTarget(15), 20.0), 60),
                        ExercisePlan(name("Hammer curl", "Curl marteau"), sets(3, RepTarget(10, 12), 14.0), 60),
                    ),
                ),
                SessionPlan(
                    name = name("Legs", "Jambes"),
                    exercises = listOf(
                        ExercisePlan(name("Back squat", "Squat"), sets(4, RepTarget(6, 8), 100.0), 180),
                        ExercisePlan(name("Romanian deadlift", "Soulevé de terre roumain"), sets(3, RepTarget(10), 80.0), 120),
                        ExercisePlan(name("Leg press", "Presse à cuisses"), sets(3, RepTarget(12), 160.0), 90),
                        ExercisePlan(name("Standing calf raise", "Mollets debout"), sets(4, RepTarget(15), 60.0, rir = 1), 60),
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
                        ),
                        ExercisePlan("Pull-up", List(3) { SetPlan(RepTarget.amrap()) }, restSeconds = 120),
                    ),
                ),
                SessionPlan(
                    name = "Lower",
                    exercises = listOf(
                        ExercisePlan("Squat", List(4) { SetPlan(RepTarget(5), 100.0, rir = 2) }, restSeconds = 180, notes = "Pause at the bottom"),
                    ),
                ),
            ),
        ),
    )
}

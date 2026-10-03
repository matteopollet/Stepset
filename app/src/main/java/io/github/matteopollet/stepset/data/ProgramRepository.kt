package io.github.matteopollet.stepset.data

import io.github.matteopollet.stepset.data.db.ProgramDao
import io.github.matteopollet.stepset.data.db.ProgramEntity
import io.github.matteopollet.stepset.domain.Program
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.freeSessionName
import io.github.matteopollet.stepset.format.DecodeResult
import io.github.matteopollet.stepset.format.ProgramCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class StoredProgram(val id: Long, val program: Program)

class ProgramRepository(
    private val dao: ProgramDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val programs: Flow<List<StoredProgram>> =
        dao.observeAll().map { list -> list.mapNotNull { it.toStored() } }

    fun observe(id: Long): Flow<StoredProgram?> = dao.observe(id).map { it?.toStored() }

    suspend fun get(id: Long): StoredProgram? = dao.get(id)?.toStored()

    /** Inserts a new program, or replaces the one with [id]. Returns the program id. */
    suspend fun save(program: Program, id: Long? = null): Long {
        val now = clock()
        val document = ProgramCodec.encode(program)
        val existing = id?.let { dao.get(it) }
        return if (existing != null) {
            dao.update(existing.copy(name = program.name, document = document, updatedAtMs = now))
            existing.id
        } else {
            dao.insert(ProgramEntity(name = program.name, document = document, createdAtMs = now, updatedAtMs = now))
        }
    }

    /** Rewrites one session's exercises, keeping the program's other sessions untouched. */
    suspend fun updateSession(id: Long, session: SessionPlan) {
        val stored = get(id) ?: return
        save(
            stored.program.copy(
                sessions = stored.program.sessions.map { if (it.name == session.name) session else it },
            ),
            id,
        )
    }

    /** Appends a session under a name free in the program: "Push", "Push (2)", … */
    suspend fun addSessionCopy(id: Long, session: SessionPlan) {
        val stored = get(id) ?: return
        save(
            stored.program.copy(
                sessions = stored.program.sessions +
                    session.copy(name = freeSessionName(session.name, stored.program.sessions.map { it.name })),
            ),
            id,
        )
    }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun export(id: Long, unit: WeightUnit): String? = get(id)?.let { ProgramCodec.encode(it.program, unit) }

    private fun ProgramEntity.toStored(): StoredProgram? =
        (ProgramCodec.decode(document) as? DecodeResult.Success)?.let { StoredProgram(id, it.program) }
}

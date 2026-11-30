package dev.waypoint.core.data.repository

import android.net.Uri
import androidx.room.withTransaction
import dev.waypoint.core.data.documents.DocumentFiles
import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.WaypointDatabase
import dev.waypoint.core.database.user.dao.ChecklistDao
import dev.waypoint.core.database.user.dao.DocumentDao
import dev.waypoint.core.database.user.dao.PlanDao
import dev.waypoint.core.model.ChecklistItem
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.StoredFile
import dev.waypoint.core.model.TravelDocument
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Everything on a trip besides flights and stays: other bookings, documents, the packing list. */
@Singleton
class TripContentRepository @Inject constructor(
    private val db: WaypointDatabase,
    private val plans: PlanDao,
    private val documents: DocumentDao,
    private val checklist: ChecklistDao,
    private val files: DocumentFiles,
) {
    // Plans
    fun observePlans(): Flow<List<Plan>> = plans.observeAll().map { l -> l.map { it.toModel() } }
    suspend fun plan(id: Long): Plan? = plans.get(id)?.toModel()
    suspend fun savePlan(p: Plan): Long = if (p.id == 0L) plans.insert(p.toEntity()) else p.id.also { plans.update(p.toEntity()) }
    suspend fun deletePlan(id: Long) { plans.delete(id); sweepFiles() }

    // Documents
    fun observeDocuments(): Flow<List<TravelDocument>> = documents.observeAll().map { l -> l.map { it.toModel() } }
    suspend fun document(id: Long): TravelDocument? = documents.get(id)?.toModel()
    fun fileFor(doc: StoredFile) = files.file(doc.name)
    suspend fun importFile(uri: Uri): Result<StoredFile> = files.import(uri)
    fun newPhotoTarget() = files.newPhotoTarget()
    fun adoptPhoto(f: java.io.File, label: String) = files.adoptPhoto(f, label)

    /**
     * Saves; a replaced file is deleted. A flight's document is owned by the flight alone (no
     * trip id), so it survives the flight being moved out of, or its trip being deleted.
     */
    suspend fun saveDocument(doc: TravelDocument): Long {
        val d = if (doc.flightId != null) doc.copy(tripId = null) else doc
        val previous = if (d.id == 0L) null else documents.get(d.id)?.fileName
        val id = if (d.id == 0L) documents.insert(d.toEntity()) else d.id.also { documents.update(d.toEntity()) }
        if (previous != null && previous != d.file?.name) files.delete(previous)
        return id
    }

    suspend fun deleteDocument(id: Long) {
        val name = documents.get(id)?.fileName
        documents.delete(id)
        name?.let { files.delete(it) }
    }

    /** Removes files left behind by cascade deletes (trip, flight, stay or plan removed). */
    suspend fun sweepFiles() = files.sweep(documents.fileNames().toSet())

    // Checklist
    fun observeChecklist(): Flow<List<ChecklistItem>> = checklist.observeAll().map { l -> l.map { it.toModel() } }

    /** Appends lines, skipping any the trip already has (case-insensitive), so templates can be re-applied. */
    suspend fun addChecklist(tripId: Long, lines: List<Pair<String, String>>, existing: List<ChecklistItem>) {
        val have = existing.filter { it.tripId == tripId }.map { it.text.trim().lowercase() }.toMutableSet()
        db.withTransaction {
            var pos = checklist.maxPosition(tripId)
            val fresh = lines.filter { (text, _) -> text.isNotBlank() && have.add(text.trim().lowercase()) }
                .map { (text, section) -> ChecklistItem(tripId = tripId, text = text.trim(), section = section, position = ++pos).toEntity() }
            if (fresh.isNotEmpty()) checklist.insertAll(fresh)
        }
    }

    suspend fun setChecked(id: Long, done: Boolean) = checklist.setDone(id, done)
    suspend fun renameItem(id: Long, text: String) = checklist.rename(id, text.trim())
    suspend fun deleteItem(id: Long) = checklist.delete(id)
    suspend fun clearChecked(tripId: Long) = checklist.clearDone(tripId)
    suspend fun uncheckAll(tripId: Long) = checklist.uncheckAll(tripId)
}

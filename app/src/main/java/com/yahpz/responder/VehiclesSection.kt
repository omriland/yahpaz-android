package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yahpz.domain.ADD_VEHICLE
import com.yahpz.domain.DEFAULT_VEHICLE_LABEL
import com.yahpz.domain.ProfileVehicle
import com.yahpz.domain.SET_DEFAULT_VEHICLE_LABEL
import com.yahpz.domain.StampTone
import com.yahpz.domain.VEHICLE_ARCHIVE_CONFIRM
import com.yahpz.domain.VEHICLE_DELETE_CONFIRM
import com.yahpz.domain.VEHICLE_MODEL_LABEL
import com.yahpz.domain.VEHICLE_PLATE_LABEL
import com.yahpz.domain.VehicleFieldsError
import com.yahpz.domain.canChooseDefaultVehicle
import com.yahpz.domain.formatPlate
import com.yahpz.domain.plateWhileTyping
import com.yahpz.domain.resolveCarLogoSlug
import com.yahpz.domain.vehicleFieldsForSave
import com.yahpz.domain.vehicleRemoveMode
import com.yahpz.domain.vehiclesEmptyText
import com.yahpz.domain.vehiclesNote
import kotlinx.coroutines.launch

private const val VEHICLES_FAILED = "טעינת הרכבים נכשלה. בדקו את החיבור ונסו שוב."

/** What the car sheet is open on. */
private sealed interface CarEdit {
    data object New : CarEdit
    data class Existing(val vehicle: ProfileVehicle) : CarEdit
}

/**
 * The person's cars. Anyone picks their main car with the star; only an admin adds, edits or
 * removes a car, as on the website. The server refuses these changes from anyone else.
 */
@Composable
internal fun VehiclesSection(app: AppModel, ui: AppUiState) {
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf<CarEdit?>(null) }
    val vehicles = ui.vehicles
    val canManage = ui.canAdmin
    LaunchedEffect(ui.userId) { if (vehicles.isEmpty()) app.reloadVehicles() }

    fun change(done: String, action: suspend () -> String?) {
        scope.launch {
            val error = action()
            app.showToast(error ?: done, if (error == null) StampTone.DONE else StampTone.PENDING)
            if (error == null) app.reloadVehicles()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("הרכבים שלי", count = vehicles.size.takeIf { it > 0 })
        vehiclesNote(canStar = canChooseDefaultVehicle(vehicles), canManage = canManage)?.let { FieldNote(note = it) }
        when {
            ui.vehiclesFailed && vehicles.isEmpty() ->
                NoteBox(VEHICLES_FAILED, tone = NoteTone.BAD, actionTitle = "ניסיון נוסף", onAction = { scope.launch { app.reloadVehicles() } })
            ui.vehiclesLoading && vehicles.isEmpty() -> LoadingBlock("טוען רכבים…")
            else -> VehicleList(
                vehicles = vehicles,
                canManage = canManage,
                onStar = { id -> change("הרכב הראשי עודכן.") { app.setDefaultVehicle(id) } },
                onRestore = { id -> change("הרכב שוחזר מהארכיון") { app.unarchiveAdminVehicle(id) } },
                onEdit = { edit = CarEdit.Existing(it) },
                onAdd = { edit = CarEdit.New },
            )
        }
    }
    edit?.takeIf { canManage }?.let { CarSheet(app, ui.userId, it, onClose = { edit = null }) }
}

@Composable
internal fun VehicleList(
    vehicles: List<ProfileVehicle>,
    canManage: Boolean,
    onStar: (String) -> Unit,
    onRestore: (String) -> Unit,
    onEdit: (ProfileVehicle) -> Unit,
    onAdd: () -> Unit,
) {
    val canStar = canChooseDefaultVehicle(vehicles)
    RecordGroup {
        if (vehicles.isEmpty()) EmptyLine(vehiclesEmptyText(canManage))
        vehicles.forEach { vehicle ->
            VehicleRow(
                vehicle = vehicle,
                canStar = canStar,
                canManage = canManage,
                onStar = onStar,
                onRestore = onRestore,
                onEdit = { onEdit(vehicle) },
            )
        }
        if (canManage) {
            RecordRow(
                title = ADD_VEHICLE,
                titleColor = FieldTheme.accent,
                onClick = onAdd,
                leading = { LeadIcon(YzIcons.Plus, tone = IconTone.ACCENT) },
            )
        }
    }
}

@Composable
private fun VehicleRow(
    vehicle: ProfileVehicle,
    canStar: Boolean,
    canManage: Boolean,
    onStar: (String) -> Unit,
    onRestore: (String) -> Unit,
    onEdit: () -> Unit,
) {
    val id = vehicle.id
    // Beside the plate, a narrow phone has no room left for the name.
    val plateBelow = LocalConfiguration.current.screenWidthDp < PLATE_BESIDE_MIN_DP
    RecordRow(
        title = vehicle.model.ifBlank { "—" } + if (vehicle.archived) " (בארכיון)" else "",
        titleColor = if (vehicle.archived) FieldTheme.textMuted else FieldTheme.textPrimary,
        meta = "הרכב הראשי לאירועים ולמשמרות".takeIf { vehicle.isDefault && canStar },
        leading = {
            if (canStar && !vehicle.archived && id != null) {
                YzIconButton(
                    if (vehicle.isDefault) YzIcons.StarFilled else YzIcons.Star,
                    if (vehicle.isDefault) DEFAULT_VEHICLE_LABEL else SET_DEFAULT_VEHICLE_LABEL,
                    onClick = { if (!vehicle.isDefault) onStar(id) },
                    tint = if (vehicle.isDefault) FieldTheme.gold else FieldTheme.textMuted,
                )
            } else {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { VehicleMark(vehicle.model) }
            }
        },
        trailing = {
            if (!plateBelow) LicensePlate(vehicle.plate)
            when {
                !canManage -> Unit
                !vehicle.archived -> YzIconButton(YzIcons.Edit, "עריכת רכב", onClick = onEdit)
                id != null -> YzIconButton(YzIcons.Refresh, "שחזור מהארכיון", onClick = { onRestore(id) })
            }
        },
        below = if (plateBelow) ({ LicensePlate(vehicle.plate) }) else null,
    )
}

internal const val PLATE_BESIDE_MIN_DP = 380

@Composable
private fun VehicleMark(model: String) {
    val slug = resolveCarLogoSlug(model)
    if (slug.isNullOrEmpty()) LeadIcon(YzIcons.Car) else CarLogo(slug)
}

@Composable
private fun CarSheet(app: AppModel, userId: String?, edit: CarEdit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val saved = (edit as? CarEdit.Existing)?.vehicle
    var plate by remember(edit) { mutableStateOf(saved?.plate?.let(::formatPlate).orEmpty()) }
    var model by remember(edit) { mutableStateOf(saved?.model.orEmpty()) }
    var error by remember(edit) { mutableStateOf<String?>(null) }
    var busy by remember(edit) { mutableStateOf(false) }
    /** "archive" or "delete", once the person asked to remove the car. */
    var removeMode by remember(edit) { mutableStateOf<String?>(null) }

    fun run(done: String, action: suspend () -> String?) {
        scope.launch {
            busy = true
            error = action()
            busy = false
            if (error == null) {
                app.showToast(done, StampTone.DONE)
                onClose()
                app.reloadVehicles()
            }
        }
    }
    fun save() {
        val fields = vehicleFieldsForSave(plate, model)
        if (fields is VehicleFieldsError) {
            error = fields.message
            return
        }
        val id = saved?.id
        run("הרכב נשמר.") { if (id == null) app.createOwnVehicle(plate, model) else app.updateOwnVehicle(id, plate, model) }
    }
    fun askRemove(id: String) {
        scope.launch {
            busy = true
            val attached = userId != null && app.isVehicleAttachedToEvents(userId, id, saved?.plate.orEmpty())
            removeMode = vehicleRemoveMode(attached)
            busy = false
        }
    }

    AdaptiveBottomSheet(onDismissRequest = { if (!busy) onClose() }) {
        SheetBody(if (saved == null) ADD_VEHICLE else "עריכת רכב") {
            FormField(
                label = VEHICLE_PLATE_LABEL,
                value = plate,
                onValueChange = {
                    plate = plateWhileTyping(it)
                    error = null
                },
                mono = true,
                ltr = true,
                keyboardType = KeyboardType.Number,
            )
            FormField(
                label = VEHICLE_MODEL_LABEL,
                value = model,
                onValueChange = {
                    model = it
                    error = null
                },
                onSubmit = ::save,
            )
            error?.let { NoteBox(it, tone = NoteTone.BAD) }
            PrimaryButton("שמירת רכב", ::save, busy = busy && removeMode == null, enabled = !busy, large = true)
            saved?.id?.let { id ->
                YzButton(
                    "הסרת רכב",
                    { askRemove(id) },
                    Modifier.fillMaxWidth(),
                    look = ButtonLook.DANGER_TEXT,
                    icon = YzIcons.Trash,
                    enabled = !busy,
                )
            }
        }
    }
    val removeId = saved?.id
    if (removeMode != null && removeId != null) {
        val archives = removeMode == "archive"
        ConfirmDialog(
            title = if (archives) "העברה לארכיון" else "מחיקת רכב",
            text = if (archives) VEHICLE_ARCHIVE_CONFIRM else VEHICLE_DELETE_CONFIRM,
            confirmTitle = if (archives) "העברה לארכיון" else "מחיקה",
            onConfirm = {
                if (archives) {
                    run("הרכב הועבר לארכיון") { app.archiveAdminVehicle(removeId) }
                } else {
                    run("הרכב נמחק") { app.deleteAdminVehicle(removeId) }
                }
            },
            onDismiss = { removeMode = null },
            danger = !archives,
            busy = busy,
            error = error,
        )
    }
}

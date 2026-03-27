package com.example.motoguardian.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.util.Locale
import kotlinx.serialization.Serializable

// --- 1. Top Level Dropdown (Maintenance Type) ---
enum class MaintenanceType(val displayName: String) {
    GENERAL_MAINTENANCE("General Maintenance"),
    SERVICE_PERIODIC("Service / Periodic Maintenance"),
    RUNNING_REPAIR("Running Repair")
}

// --- 2. Headers for Dropdown 2 (Groups) ---
enum class MaintenanceGroup(val displayName: String) {
    // General Groups
    CHAIN_DRIVETRAIN("Chain & Drivetrain"),
    CONTROLS("Controls"),
    TYRES_WHEELS("Tyres & Wheels"),
    BRAKES("Brakes"),
    ENGINE_COOLING("Engine & Cooling"),
    AIR_INTAKE("Air & Intake"),
    ELECTRICAL("Electrical"),
    GENERAL_INSPECTION("General Inspection"),

    // Service/Repair Groups
    ENGINE("Engine"),
    DRIVETRAIN("Drivetrain"),
    COOLING_SYSTEM("Cooling System"),
    FUEL_SYSTEM("Fuel System"),
    SUSPENSION_BEARINGS("Suspension & Bearings"),
    BODY_CONTROLS("Body & Controls"),
    EXHAUST("Exhaust"),
    WHEELS_TYRES("Wheels & Tyres"),

    NONE("General") // Fallback
}

// --- 3. The Specific Parts/Tasks (Dropdown 2 Items) ---
enum class MaintenanceCategory(
    val displayName: String,
    val group: MaintenanceGroup,
    // Defines which top-level types this part belongs to
    val compatibleTypes: Set<MaintenanceType>
) {
    // === GENERAL MAINTENANCE (Routine Checks) ===
    CHAIN_LUBRICATION("Chain Lubrication", MaintenanceGroup.CHAIN_DRIVETRAIN, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    CHAIN_CLEANING("Chain Cleaning", MaintenanceGroup.CHAIN_DRIVETRAIN, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    CHAIN_PLAY_ADJUSTMENT("Chain Play Adjustment", MaintenanceGroup.CHAIN_DRIVETRAIN, setOf(MaintenanceType.GENERAL_MAINTENANCE)),

    CLUTCH_PLAY_ADJUSTMENT("Clutch Play Adjustment", MaintenanceGroup.CONTROLS, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    BRAKE_LEVER_FREE_PLAY("Brake Lever Free Play Adjustment", MaintenanceGroup.CONTROLS, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    THROTTLE_FREE_PLAY("Throttle Free Play Adjustment", MaintenanceGroup.CONTROLS, setOf(MaintenanceType.GENERAL_MAINTENANCE)),

    TYRE_PRESSURE_CHECK("Tyre Pressure Check", MaintenanceGroup.TYRES_WHEELS, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    WHEEL_ALIGNMENT_CHECK("Wheel Alignment Check", MaintenanceGroup.TYRES_WHEELS, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    WHEEL_SPOKE_TENSION("Wheel Spoke Tension Check", MaintenanceGroup.TYRES_WHEELS, setOf(MaintenanceType.GENERAL_MAINTENANCE)),

    BRAKE_PAD_WEAR_INSPECTION("Brake Pad Wear Inspection", MaintenanceGroup.BRAKES, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    BRAKE_FLUID_LEVEL_CHECK("Brake Fluid Level Check", MaintenanceGroup.BRAKES, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    BRAKE_LEVER_TRAVEL_CHECK("Brake Lever Travel Check", MaintenanceGroup.BRAKES, setOf(MaintenanceType.GENERAL_MAINTENANCE)),

    ENGINE_OIL_LEVEL_CHECK("Engine Oil Level Check", MaintenanceGroup.ENGINE_COOLING, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    COOLANT_LEVEL_CHECK("Coolant Level Check", MaintenanceGroup.ENGINE_COOLING, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    VISUAL_OIL_LEAK_INSPECTION("Visual Oil Leak Inspection", MaintenanceGroup.ENGINE_COOLING, setOf(MaintenanceType.GENERAL_MAINTENANCE)),

    AIR_FILTER_CLEANING("Air Filter Cleaning", MaintenanceGroup.AIR_INTAKE, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    INTAKE_HOSE_INSPECTION("Intake Hose Inspection", MaintenanceGroup.AIR_INTAKE, setOf(MaintenanceType.GENERAL_MAINTENANCE)),

    BATTERY_HEALTH_CHECK("Battery Health Check", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    LIGHTS_INDICATORS_CHECK("Lights & Indicators Check", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    HORN_CHECK("Horn Check", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    FUSE_INSPECTION("Fuse Inspection", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.GENERAL_MAINTENANCE)),

    NUT_BOLT_TIGHTNESS("Nut & Bolt Tightness Check", MaintenanceGroup.GENERAL_INSPECTION, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    CHASSIS_VISUAL_INSPECTION("Chassis Visual Inspection", MaintenanceGroup.GENERAL_INSPECTION, setOf(MaintenanceType.GENERAL_MAINTENANCE)),
    LUBRICATION_MOVING_JOINTS("Lubrication of Moving Joints", MaintenanceGroup.GENERAL_INSPECTION, setOf(MaintenanceType.GENERAL_MAINTENANCE)),


    // === COMMON PARTS (Shared by Service & Repair) ===

    // Engine
    ENGINE_OIL("Engine Oil", MaintenanceGroup.ENGINE, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    OIL_FILTER("Oil Filter", MaintenanceGroup.ENGINE, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    AIR_FILTER("Air Filter", MaintenanceGroup.ENGINE, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    SPARK_PLUG("Spark Plug", MaintenanceGroup.ENGINE, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    CLUTCH_PLATES("Clutch Plates", MaintenanceGroup.ENGINE, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    VALVE_TRAIN("Valve Train (Tappet / Shim)", MaintenanceGroup.ENGINE, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    GASKETS_SEALS("Gaskets & Oil Seals", MaintenanceGroup.ENGINE, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // Drivetrain
    CHAIN_SPROCKET_KIT("Chain & Sprocket Kit", MaintenanceGroup.DRIVETRAIN, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    CHAIN_LINKS("Chain Links (Master Link)", MaintenanceGroup.DRIVETRAIN, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // Cooling
    COOLANT("Coolant", MaintenanceGroup.COOLING_SYSTEM, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    RADIATOR_HOSE("Radiator Hose", MaintenanceGroup.COOLING_SYSTEM, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    RADIATOR_FAN("Radiator Fan Motor", MaintenanceGroup.COOLING_SYSTEM, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    WATER_PUMP("Water Pump", MaintenanceGroup.COOLING_SYSTEM, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // Brakes
    BRAKE_PADS_SHOES("Brake Pads / Shoes", MaintenanceGroup.BRAKES, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    BRAKE_DISC("Brake Disc (Rotor)", MaintenanceGroup.BRAKES, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    BRAKE_CALIPER("Brake Caliper", MaintenanceGroup.BRAKES, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    MASTER_CYLINDER("Master Cylinder", MaintenanceGroup.BRAKES, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    BRAKE_FLUID("Brake Fluid", MaintenanceGroup.BRAKES, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // Fuel
    FUEL_FILTER("Fuel Filter", MaintenanceGroup.FUEL_SYSTEM, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    FUEL_PUMP("Fuel Pump", MaintenanceGroup.FUEL_SYSTEM, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    FUEL_INJECTOR("Fuel Injector / Carburetor", MaintenanceGroup.FUEL_SYSTEM, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // Suspension
    FRONT_FORK_OIL("Front Fork Oil", MaintenanceGroup.SUSPENSION_BEARINGS, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    FORK_OIL_SEALS("Fork Oil Seals", MaintenanceGroup.SUSPENSION_BEARINGS, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    REAR_SHOCK("Rear Suspension / Shock", MaintenanceGroup.SUSPENSION_BEARINGS, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    STEERING_CONE("Steering Cone (Headset)", MaintenanceGroup.SUSPENSION_BEARINGS, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    WHEEL_BEARINGS("Wheel Bearings", MaintenanceGroup.SUSPENSION_BEARINGS, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // Electrical
    BATTERY("Battery", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    STARTER_MOTOR("Starter Motor", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    IGNITION_COIL("Ignition Coil", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    SENSORS("Sensors (ABS / O2 / MAP / TPS)", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    FUSES("Fuses", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    WIRING_HARNESS("Wiring Harness", MaintenanceGroup.ELECTRICAL, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // Wheels
    TYRES("Tyres", MaintenanceGroup.WHEELS_TYRES, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    WHEEL_RIM("Wheel Rim", MaintenanceGroup.WHEELS_TYRES, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    SPOKES("Spokes", MaintenanceGroup.WHEELS_TYRES, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // Body
    HANDLEBAR("Handlebar", MaintenanceGroup.BODY_CONTROLS, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    SWITCHGEAR("Switchgear", MaintenanceGroup.BODY_CONTROLS, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    BODY_PANELS("Body Panels", MaintenanceGroup.BODY_CONTROLS, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    CRASH_GUARD("Crash Guard", MaintenanceGroup.BODY_CONTROLS, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // Exhaust
    EXHAUST_GASKETS("Exhaust Gaskets", MaintenanceGroup.EXHAUST, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),
    MUFFLER("Muffler / Silencer", MaintenanceGroup.EXHAUST, setOf(MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR)),

    // --- ADDED: OTHER OPTION ---
    OTHER("Other", MaintenanceGroup.NONE, setOf(MaintenanceType.GENERAL_MAINTENANCE, MaintenanceType.SERVICE_PERIODIC, MaintenanceType.RUNNING_REPAIR));


    // Compatibility for existing code
    val isLoggingOnly: Boolean
        get() = compatibleTypes.contains(MaintenanceType.GENERAL_MAINTENANCE) && compatibleTypes.size == 1
}

enum class ReminderType {
    KM_BASED,
    DATE_BASED;

    val displayName: String
        get() = this.name.replace('_', ' ').lowercase(Locale.getDefault())
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
}

// Type Converters for Room
class MaintenanceConverters {
    @TypeConverter
    fun fromMaintenanceCategory(category: MaintenanceCategory?): String? {
        return category?.name
    }

    @TypeConverter
    fun toMaintenanceCategory(categoryName: String?): MaintenanceCategory? {
        return categoryName?.let {
            try {
                MaintenanceCategory.valueOf(it)
            } catch (e: IllegalArgumentException) {
                // Fallback for old categories
                MaintenanceCategory.entries.firstOrNull()
            }
        }
    }

    @TypeConverter
    fun fromReminderType(reminderType: ReminderType?): String? {
        return reminderType?.name
    }

    @TypeConverter
    fun toReminderType(reminderTypeName: String?): ReminderType? {
        return reminderTypeName?.let { ReminderType.valueOf(it) }
    }

    @TypeConverter
    fun fromMaintenanceType(type: MaintenanceType?): String? {
        return type?.name
    }

    @TypeConverter
    fun toMaintenanceType(typeName: String?): MaintenanceType? {
        return typeName?.let {
            try {
                MaintenanceType.valueOf(it)
            } catch (e: IllegalArgumentException) {
                MaintenanceType.GENERAL_MAINTENANCE
            }
        }
    }
}

@Entity(tableName = "maintenance_tasks")
@TypeConverters(MaintenanceConverters::class) // Apply converters to the entity
@Serializable
data class MaintenanceTask(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    var name: String,
    var category: MaintenanceCategory = MaintenanceCategory.CHAIN_LUBRICATION,
    var maintenanceType: MaintenanceType = MaintenanceType.GENERAL_MAINTENANCE,
    var reminderType: ReminderType = ReminderType.KM_BASED,
    var intervalKilometers: Int = 0,
    var lastCompletedOdometer: Int = 0,
    var targetDueDate: Long? = null,
    var dateInterval: Int? = null,
    var lastCompletedDate: Long? = null,
    var notes: String? = null
) {
    val nextDueOdometer: Int?
        get() = if (reminderType == ReminderType.KM_BASED && intervalKilometers > 0) {
            lastCompletedOdometer + intervalKilometers
        } else {
            null
        }
}
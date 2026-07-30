package app.lawnchair.availability

import android.content.ComponentName
import android.content.Context
import android.os.UserHandle
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.util.ComponentKey
import java.time.DayOfWeek
import java.time.LocalDate

object AppAvailability {
    fun availableDays(context: Context, component: ComponentName, user: UserHandle): Set<DayOfWeek> {
        val value = PreferenceManager.getInstance(context).appAvailability[ComponentKey(component, user)]
            ?: return DayOfWeek.entries.toSet()
        return value.split(',').mapNotNull { it.toIntOrNull()?.let(DayOfWeek::of) }.toSet()
    }

    fun setAvailableDays(context: Context, component: ComponentName, user: UserHandle, days: Set<DayOfWeek>) {
        PreferenceManager.getInstance(context).appAvailability[ComponentKey(component, user)] =
            days.sortedBy(DayOfWeek::getValue).joinToString(",") { it.value.toString() }
    }

    @JvmStatic
    fun isAvailable(context: Context, component: ComponentName, user: UserHandle): Boolean =
        LocalDate.now().dayOfWeek in availableDays(context, component, user)
}

package com.example.ui.tools

import androidx.annotation.StringRes
import com.example.R
import java.util.Locale
import kotlin.math.abs

enum class UnitCategory(@StringRes val labelRes: Int) {
    ILLUMINANCE(R.string.unit_cat_light),
    LENGTH(R.string.unit_cat_length),
    DATA(R.string.unit_cat_data),
    TEMPERATURE(R.string.unit_cat_temp),
    SPEED(R.string.unit_cat_speed),
    POWER(R.string.unit_cat_power)
}

data class UnitDef(
    val symbol: String,
    @StringRes val nameRes: Int,
    val toBaseFactor: Double = 1.0
)

object UnitConverter {

    fun unitsFor(category: UnitCategory): List<UnitDef> = when (category) {
        UnitCategory.ILLUMINANCE -> listOf(
            UnitDef("lx", R.string.unit_lux, 1.0),
            UnitDef("fc", R.string.unit_foot_candle, 10.7639104),
            UnitDef("ph", R.string.unit_phot, 10000.0),
            UnitDef("nx", R.string.unit_nox, 0.001)
        )

        UnitCategory.LENGTH -> listOf(
            UnitDef("mm", R.string.unit_mm, 0.001),
            UnitDef("cm", R.string.unit_cm, 0.01),
            UnitDef("m", R.string.unit_m, 1.0),
            UnitDef("km", R.string.unit_km, 1000.0),
            UnitDef("in", R.string.unit_in, 0.0254),
            UnitDef("ft", R.string.unit_ft, 0.3048),
            UnitDef("yd", R.string.unit_yd, 0.9144),
            UnitDef("mi", R.string.unit_mi, 1609.344)
        )

        UnitCategory.DATA -> listOf(
            UnitDef("B", R.string.unit_byte, 1.0),
            UnitDef("KB", R.string.unit_kb, 1000.0),
            UnitDef("MB", R.string.unit_mb, 1_000_000.0),
            UnitDef("GB", R.string.unit_gb, 1_000_000_000.0),
            UnitDef("TB", R.string.unit_tb, 1_000_000_000_000.0),
            UnitDef("KiB", R.string.unit_kib, 1024.0),
            UnitDef("MiB", R.string.unit_mib, 1_048_576.0),
            UnitDef("GiB", R.string.unit_gib, 1_073_741_824.0)
        )

        UnitCategory.TEMPERATURE -> listOf(
            UnitDef("°C", R.string.unit_celsius),
            UnitDef("°F", R.string.unit_fahrenheit),
            UnitDef("K", R.string.unit_kelvin)
        )

        UnitCategory.SPEED -> listOf(
            UnitDef("m/s", R.string.unit_mps, 1.0),
            UnitDef("km/h", R.string.unit_kmh, 1.0 / 3.6),
            UnitDef("mph", R.string.unit_mph, 0.44704),
            UnitDef("kn", R.string.unit_knot, 0.514444)
        )

        UnitCategory.POWER -> listOf(
            UnitDef("mW", R.string.unit_mw, 0.001),
            UnitDef("W", R.string.unit_w, 1.0),
            UnitDef("kW", R.string.unit_kw, 1000.0),
            UnitDef("hp", R.string.unit_hp, 745.699872),
            UnitDef("BTU/h", R.string.unit_btuh, 0.29307107)
        )
    }

    fun convert(value: Double, from: UnitDef, to: UnitDef, category: UnitCategory): Double {
        if (category == UnitCategory.TEMPERATURE) {
            val celsius = when (from.symbol) {
                "°C" -> value
                "°F" -> (value - 32.0) * 5.0 / 9.0
                "K" -> value - 273.15
                else -> value
            }
            return when (to.symbol) {
                "°C" -> celsius
                "°F" -> celsius * 9.0 / 5.0 + 32.0
                "K" -> celsius + 273.15
                else -> celsius
            }
        }
        val base = value * from.toBaseFactor
        return base / to.toBaseFactor
    }

    fun formatResult(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "—"
        val absVal = abs(value)
        return when {
            absVal == 0.0 -> "0"
            absVal >= 1_000_000.0 || absVal < 0.0001 -> String.format(Locale.US, "%.4e", value)
            absVal >= 100.0 -> String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
            else -> String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
    }
}

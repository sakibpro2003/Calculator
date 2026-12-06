package com.bytecalc.app.engine

import java.math.BigDecimal

/** factor = how many base units one of this unit is. */
data class MeasureUnit(val name: String, val symbol: String, val factor: Double)

data class UnitCategory(val name: String, val units: List<MeasureUnit>, val special: String? = null)

object Units {
    val categories: List<UnitCategory> = listOf(
        UnitCategory("Length", listOf(
            MeasureUnit("Millimetre", "mm", 0.001), MeasureUnit("Centimetre", "cm", 0.01), MeasureUnit("Metre", "m", 1.0),
            MeasureUnit("Kilometre", "km", 1000.0), MeasureUnit("Inch", "in", 0.0254), MeasureUnit("Foot", "ft", 0.3048),
            MeasureUnit("Yard", "yd", 0.9144), MeasureUnit("Mile", "mi", 1609.344), MeasureUnit("Nautical mile", "nmi", 1852.0),
            MeasureUnit("Micrometre", "µm", 1e-6), MeasureUnit("Nanometre", "nm", 1e-9), MeasureUnit("Light year", "ly", 9.4607304725808e15)
        )),
        UnitCategory("Area", listOf(
            MeasureUnit("Square metre", "m2", 1.0), MeasureUnit("Square km", "km2", 1e6), MeasureUnit("Square cm", "cm2", 1e-4),
            MeasureUnit("Square foot", "ft2", 0.09290304), MeasureUnit("Square inch", "in2", 0.00064516),
            MeasureUnit("Square yard", "yd2", 0.83612736), MeasureUnit("Acre", "acre", 4046.8564224), MeasureUnit("Hectare", "ha", 10000.0),
            MeasureUnit("Decimal (shotangsho)", "dec", 40.468564224), MeasureUnit("Katha", "katha", 66.8901), MeasureUnit("Bigha", "bigha", 1337.803776)
        )),
        UnitCategory("Volume", listOf(
            MeasureUnit("Millilitre", "ml", 0.001), MeasureUnit("Litre", "l", 1.0), MeasureUnit("Cubic metre", "m3", 1000.0),
            MeasureUnit("Cubic cm", "cm3", 0.001), MeasureUnit("US gallon", "gal", 3.785411784), MeasureUnit("UK gallon", "ukgal", 4.54609),
            MeasureUnit("US cup", "cup", 0.2365882365), MeasureUnit("US fl oz", "floz", 0.0295735295625),
            MeasureUnit("Tablespoon", "tbsp", 0.01478676478125), MeasureUnit("Teaspoon", "tsp", 0.00492892159375), MeasureUnit("Cubic foot", "ft3", 28.316846592)
        )),
        UnitCategory("Mass", listOf(
            MeasureUnit("Milligram", "mg", 1e-6), MeasureUnit("Gram", "g", 0.001), MeasureUnit("Kilogram", "kg", 1.0),
            MeasureUnit("Tonne", "t", 1000.0), MeasureUnit("Pound", "lb", 0.45359237), MeasureUnit("Ounce", "oz", 0.028349523125),
            MeasureUnit("Stone", "st", 6.35029318), MeasureUnit("Maund (mon)", "maund", 37.3242), MeasureUnit("Seer", "seer", 0.933105),
            MeasureUnit("Tola (bhori)", "tola", 0.0116638125), MeasureUnit("Carat", "ct", 0.0002)
        )),
        UnitCategory("Temperature", listOf(
            MeasureUnit("Celsius", "°C", 1.0), MeasureUnit("Fahrenheit", "°F", 1.0), MeasureUnit("Kelvin", "K", 1.0), MeasureUnit("Rankine", "°R", 1.0)
        ), special = "temp"),
        UnitCategory("Speed", listOf(
            MeasureUnit("m/s", "m/s", 1.0), MeasureUnit("km/h", "km/h", 1 / 3.6), MeasureUnit("mph", "mph", 0.44704),
            MeasureUnit("Knot", "kn", 0.514444444), MeasureUnit("ft/s", "ft/s", 0.3048), MeasureUnit("Mach (sea level)", "Ma", 340.29)
        )),
        UnitCategory("Time", listOf(
            MeasureUnit("Nanosecond", "ns", 1e-9), MeasureUnit("Microsecond", "µs", 1e-6), MeasureUnit("Millisecond", "ms", 0.001),
            MeasureUnit("Second", "s", 1.0), MeasureUnit("Minute", "min", 60.0), MeasureUnit("Hour", "h", 3600.0), MeasureUnit("Day", "d", 86400.0),
            MeasureUnit("Week", "wk", 604800.0), MeasureUnit("Month (avg)", "mo", 2629746.0), MeasureUnit("Year (365.25 d)", "yr", 31557600.0)
        )),
        UnitCategory("Data", listOf(
            MeasureUnit("Bit", "bit", 0.125), MeasureUnit("Byte", "B", 1.0), MeasureUnit("Kilobit", "kbit", 125.0),
            MeasureUnit("Kilobyte (1000)", "KB", 1e3), MeasureUnit("Kibibyte (1024)", "KiB", 1024.0),
            MeasureUnit("Megabit", "Mbit", 125000.0), MeasureUnit("Megabyte (1000)", "MB", 1e6), MeasureUnit("Mebibyte (1024)", "MiB", 1048576.0),
            MeasureUnit("Gigabit", "Gbit", 1.25e8), MeasureUnit("Gigabyte (1000)", "GB", 1e9), MeasureUnit("Gibibyte (1024)", "GiB", 1073741824.0),
            MeasureUnit("Terabyte (1000)", "TB", 1e12), MeasureUnit("Tebibyte (1024)", "TiB", 1099511627776.0)
        )),
        UnitCategory("Pressure", listOf(
            MeasureUnit("Pascal", "Pa", 1.0), MeasureUnit("Kilopascal", "kPa", 1000.0), MeasureUnit("Bar", "bar", 1e5),
            MeasureUnit("Atmosphere", "atm", 101325.0), MeasureUnit("PSI", "psi", 6894.757293168), MeasureUnit("mmHg (Torr)", "mmHg", 133.322387415)
        )),
        UnitCategory("Energy", listOf(
            MeasureUnit("Joule", "J", 1.0), MeasureUnit("Kilojoule", "kJ", 1000.0), MeasureUnit("Calorie", "cal", 4.184),
            MeasureUnit("Kilocalorie", "kcal", 4184.0), MeasureUnit("Watt hour", "Wh", 3600.0), MeasureUnit("Kilowatt hour (unit)", "kWh", 3.6e6),
            MeasureUnit("Electronvolt", "eV", 1.602176634e-19), MeasureUnit("BTU", "BTU", 1055.05585262)
        )),
        UnitCategory("Power", listOf(
            MeasureUnit("Watt", "W", 1.0), MeasureUnit("Kilowatt", "kW", 1000.0), MeasureUnit("Megawatt", "MW", 1e6),
            MeasureUnit("Horsepower (mech)", "hp", 745.69987158227), MeasureUnit("Metric HP", "PS", 735.49875), MeasureUnit("BTU/hour", "BTU/h", 0.29307107)
        )),
        UnitCategory("Angle", listOf(
            MeasureUnit("Degree", "°", 1.0), MeasureUnit("Radian", "rad", 57.29577951308232), MeasureUnit("Gradian", "grad", 0.9),
            MeasureUnit("Arcminute", "′", 1 / 60.0), MeasureUnit("Arcsecond", "″", 1 / 3600.0), MeasureUnit("Turn", "turn", 360.0)
        )),
        UnitCategory("Fuel", listOf(
            MeasureUnit("km per litre", "km/L", 1.0), MeasureUnit("Litres per 100 km", "L/100km", 1.0),
            MeasureUnit("Miles per gallon (US)", "mpg", 0.425143707), MeasureUnit("Miles per gallon (UK)", "mpgUK", 0.35400619)
        ), special = "fuel"),
        UnitCategory("Frequency", listOf(
            MeasureUnit("Hertz", "Hz", 1.0), MeasureUnit("Kilohertz", "kHz", 1e3), MeasureUnit("Megahertz", "MHz", 1e6),
            MeasureUnit("Gigahertz", "GHz", 1e9), MeasureUnit("RPM", "rpm", 1 / 60.0)
        ))
    )

    fun convert(cat: UnitCategory, value: Double, from: MeasureUnit, to: MeasureUnit): Double = when (cat.special) {
        "temp" -> {
            val c = when (from.symbol) { "°F" -> (value - 32) * 5 / 9; "K" -> value - 273.15; "°R" -> (value - 491.67) * 5 / 9; else -> value }
            when (to.symbol) { "°F" -> c * 9 / 5 + 32; "K" -> c + 273.15; "°R" -> (c + 273.15) * 9 / 5; else -> c }
        }
        "fuel" -> {
            // base = km per litre; L/100km is inverse
            val kmpl = if (from.symbol == "L/100km") 100 / value else value * from.factor
            if (to.symbol == "L/100km") 100 / kmpl else kmpl / to.factor
        }
        else -> value * from.factor / to.factor
    }

    /**
     * Unit-aware arithmetic: "5 km + 300 m" → 5.3 km. Add "in m" / "to ft" at the end to pick the result unit.
     * Returns formatted text, or throws CalcException.
     */
    fun unitMath(input: String): String {
        var src = input.trim()
        var target: String? = null
        Regex("\\s+(in|to)\\s+(\\S+)$").find(src)?.let { target = it.groupValues[2]; src = src.substring(0, it.range.first) }
        val all = categories.filter { it.special == null }
        val numUnit = Regex("(\\d+(?:\\.\\d+)?)\\s*([A-Za-zµ°/0-9]+)")
        val found = numUnit.findAll(src).toList()
        if (found.isEmpty()) throw CalcException("Write like: 5 km + 300 m")
        val cat = all.firstOrNull { c ->
            found.all { m -> c.units.any { it.symbol == m.groupValues[2] } } && (target == null || c.units.any { it.symbol == target })
        } ?: throw CalcException("Units don't match one category")
        val first = cat.units.first { it.symbol == found[0].groupValues[2] }
        val out = target?.let { t -> cat.units.first { it.symbol == t } } ?: first
        val expr = numUnit.replace(src) { m ->
            val u = cat.units.first { it.symbol == m.groupValues[2] }
            "(" + BigDecimal(m.groupValues[1]).multiply(BigDecimal(u.factor)).toPlainString() + ")"
        }
        val base = Engine.eval(expr).toDouble()
        return Fmt.d(base / out.factor, 12) + " " + out.symbol
    }
}

package com.skycompanion.app

import kotlin.math.abs

/** Compares each reading with the one before and decides what to say. */
class Flight(private val say: (String) -> Unit) {
    private val before = mutableMapOf<String, Any>()
    private var greeted = false
    private var taxied = false
    private var rolling = false
    private var flown = false
    private var high = false
    private var impactBefore = 0.0
    private var touchdownAt = 0L
    private var lastChat = System.currentTimeMillis()

    fun reset() {
        before.clear()
        taxied = false
        rolling = false
        flown = false
        high = false
        touchdownAt = 0L
    }

    fun update(read: (String) -> Any?): String {
        fun flag(name: String) = read(name) as? Boolean
        fun number(name: String) = (read(name) as? Number)?.toDouble()

        val onGround = flag("aircraft/0/is_on_ground") ?: return "Connected. Waiting for data..."
        val speed = number("aircraft/0/groundspeed") ?: 0.0
        val height = number("aircraft/0/altitude_agl") ?: 0.0
        val climb = number("aircraft/0/vertical_speed") ?: 0.0
        val engines = flag("aircraft/0/systems/engines/are_all_engines_on")
        val gear = flag("aircraft/0/systems/landing_gear/lever_state")
        val flaps = number("aircraft/0/systems/flaps/state")
        val autopilot = flag("aircraft/0/systems/autopilot/on")
        val parking = flag("aircraft/0/systems/parking_brake/state")
        val impact = number("aircraft/0/systems/reliability/landing_gear/last_impact/time_utc_seconds") ?: 0.0
        val now = System.currentTimeMillis()

        /** True only when a value differs from the last reading. */
        fun changed(key: String, value: Any?): Boolean {
            if (value == null) return false
            val old = before.put(key, value)
            return old != null && old != value
        }

        if (!greeted) {
            say("welcome")
            greeted = true
        }
        if (changed("engines", engines) && engines == true) say("engines")
        if (changed("flaps", flaps)) say("flaps")
        if (changed("autopilot", autopilot)) say(if (autopilot == true) "apOn" else "apOff")
        if (changed("gear", gear) && !onGround) say(if (climb > 0) "gearUp" else "gearDown")

        if (onGround && !flown) {
            if (!taxied && speed > 2 && speed < 20) { say("taxi"); taxied = true }
            if (!rolling && speed > 25) { say("takeoff"); rolling = true }
        }

        if (changed("ground", onGround)) {
            if (!onGround) {
                say("airborne")
                flown = true
                impactBefore = impact
                lastChat = now
            } else if (flown) {
                touchdownAt = now
            }
        }

        // Wait a moment after touchdown so the game can record the impact.
        if (touchdownAt != 0L && now - touchdownAt > 2000) {
            val sink = number("aircraft/0/systems/reliability/landing_gear/last_impact/sink_rate_fpm")
            val fresh = impact != impactBefore && sink != null
            say(if (!fresh) "landed" else if (abs(sink!!) < 150) "butter" else if (abs(sink) > 400) "hard" else "landed")
            touchdownAt = 0L
        }

        if (!onGround) {
            if (height > 2500) high = true
            if (high && height < 1500 && climb < 0) { say("approach"); high = false }
            if (height > 5000 && abs(climb) < 2 && now - lastChat > 240_000) {
                say("chat")
                lastChat = now
            }
        }

        if (changed("parking", parking) && parking == true && flown && onGround) {
            say("parked")
            flown = false
            taxied = false
            rolling = false
        }

        return "Speed ${speed.toInt()}  Height ${height.toInt()}  Climb ${climb.toInt()}"
    }
}

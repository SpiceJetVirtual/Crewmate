package com.skycompanion.app

/** Add your own lines inside any list. Keep the quotes and the commas. */
object Phrases {
    private val lines = mapOf(
        "welcome" to listOf("Welcome aboard, Captain.", "Good to see you, Captain. Ready when you are.", "Captain on deck. Let's go flying."),
        "engines" to listOf("Engines are running. Sounds healthy.", "All engines on. I love that sound.", "Engines alive. Let's get moving."),
        "taxi" to listOf("We're rolling. Nice and easy on the taxiway.", "Taxiing now. Watch those corners.", "Off we go. No racing on the ground, please."),
        "takeoff" to listOf("Here we go. Hold her straight.", "Takeoff roll. Eyes on the speed.", "Full power. This is the fun part."),
        "airborne" to listOf("And we're flying!", "Wheels off the ground. Beautiful.", "Positive climb. Well done."),
        "gearUp" to listOf("Gear coming up.", "Tucking the wheels away.", "Gear up. Nice and clean."),
        "gearDown" to listOf("Gear coming down.", "Wheels out. Good call.", "Gear down. Ready for the ground."),
        "flaps" to listOf("Flaps moving.", "Flaps changed.", "I see those flaps."),
        "apOn" to listOf("Autopilot on. You can relax a little.", "The computer has it. Coffee time?", "Autopilot engaged."),
        "apOff" to listOf("Autopilot off. She's all yours.", "You're hand flying now.", "Autopilot disconnected. Stay sharp."),
        "approach" to listOf("Getting close. Stay on your speed.", "On approach. You've got this.", "Runway coming up. Small corrections."),
        "butter" to listOf("Butter! What a landing.", "Did we even touch down? Beautiful.", "Smooth as silk, Captain."),
        "landed" to listOf("We're down. Nicely done.", "Welcome back to the ground.", "Touchdown. Keep her straight."),
        "hard" to listOf("Oof. That one woke the passengers.", "Firm landing. My back felt that.", "Well, we are definitely on the ground."),
        "parked" to listOf("Parking brake set. Great flight, Captain.", "We've arrived. Thanks for flying with me.", "All parked. Same time tomorrow?"),
        "chat" to listOf("Quiet up here. What did you have for dinner?", "Long flights make me think. Where would you go in real life?", "Look outside for a second. Not a bad office.", "Don't forget to drink some water.", "What made you start flying?")
    )
    private val last = mutableMapOf<String, String>()

    fun pick(key: String): String {
        val all = lines.getValue(key)
        val choice = all.filter { it != last[key] }.random()
        last[key] = choice
        return choice
    }
}

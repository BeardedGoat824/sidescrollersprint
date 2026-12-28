package com.beardedgoat.sidescrollersprint

/**
 * The show is in six acts. Each has its own scenery, song and things to dodge, and starts at a
 * score of [from]. The last one goes on until the crash, faster and faster.
 *
 * [gaps] is the shortest and longest time between two obstacles, in seconds. [kinds] is what turns
 * up: a kind listed twice comes twice as often. [rings] is how big the burning rings are.
 */
enum class Act(val from: Int, val gaps: ClosedFloatingPointRange<Float>, vararg val kinds: Kind, val rings: Float = 1f) {
    MIDWAY(0, 1.0f..2.0f, Kind.BOX, Kind.CLOWN, Kind.BLADE),

    /** You see double. */
    MIRRORS(25, 1.0f..1.8f, Kind.TWINS, Kind.TWINS, Kind.BOX, Kind.CLOWN, Kind.BLADE),

    /** Things jump out at you. */
    GHOST_TRAIN(50, 1.0f..1.7f, Kind.JACK, Kind.JACK, Kind.TWINS, Kind.BOX, Kind.CLOWN, Kind.BLADE),

    /** The strongman rolls his weights at you. */
    STRONGMAN(75, 0.95f..1.5f, Kind.WEIGHT),

    /** Big rings to learn on. The last act has the small ones. */
    BIG_TOP(90, 0.95f..1.6f, Kind.TRAPEZE, Kind.TRAPEZE, Kind.HOOP, Kind.HOOP, Kind.BOX, Kind.CLOWN, Kind.BLADE, rings = 1.3f),
    RINGMASTER(125, 0.9f..1.4f, Kind.TRAPEZE, Kind.HOOP, Kind.JACK, Kind.TWINS, Kind.CLOWN, Kind.BOX, Kind.BLADE);

    val next get() = entries.getOrNull(ordinal + 1)
}

/** Passing nearer than [near] without touching is a near miss, worth an extra point. */
enum class Kind(val near: Float) {
    /** Low: any hop clears it. */
    BOX(18f),

    /** Tall: hold on for a full jump. */
    CLOWN(30f),

    /** Two boxes too close to land between: one full jump over both. */
    TWINS(0f),

    /** Looks like a box until a clown shoots out just before you get there. */
    JACK(30f),

    /** Hangs from above: stay on the ground. */
    TRAPEZE(18f),

    /** Swings so low that only a slide gets under it, on a pole too high to jump over. */
    BLADE(15f),

    /** A burning ring: hop through it, not too high. */
    HOOP(26f),

    /** Rolls towards you, faster than the ground moves. */
    WEIGHT(20f),
}

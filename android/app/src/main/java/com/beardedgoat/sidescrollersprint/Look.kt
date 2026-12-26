package com.beardedgoat.sidescrollersprint

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/** What an act is called and looks like. Colours are pairs from far to near. */
class Look(
    @param:StringRes val title: Int,
    @param:StringRes val tip: Int,
    @param:DrawableRes val sky: Int,
    @param:DrawableRes val moon: Int?,
    val moonlight: Int,
    @param:DrawableRes val far: Int,
    @param:DrawableRes val near: Int,
    /** The picture for the low boxes. */
    @param:DrawableRes val box: Int,
    val ground: Pair<Int, Int>,
    val stripes: Pair<Int, Int>,
)

private val LOOKS = mapOf(
    Act.MIDWAY to Look(
        R.string.act_midway, R.string.tip_midway,
        R.drawable.sky, R.drawable.moon, 0x78FF6A2C, R.drawable.fair_far, R.drawable.fair_near, R.drawable.block_low,
        0xFF1C0710.toInt() to 0xFF0E0409.toInt(), 0xFF2A0810.toInt() to 0xFF480D1A.toInt(),
    ),
    Act.MIRRORS to Look(
        R.string.act_mirrors, R.string.tip_mirrors,
        R.drawable.sky_mirrors, R.drawable.moon_mirrors, 0x786AC8FF, R.drawable.fair_far_mirrors, R.drawable.fair_near_mirrors, R.drawable.block_shard,
        0xFF0E0820.toInt() to 0xFF070412.toInt(), 0xFF180C34.toInt() to 0xFF3A1A6E.toInt(),
    ),
    Act.GHOST_TRAIN to Look(
        R.string.act_ghost_train, R.string.tip_ghost_train,
        R.drawable.sky_ghosts, R.drawable.moon_ghosts, 0x6EB4FF6A, R.drawable.fair_far_ghosts, R.drawable.fair_near_ghosts, R.drawable.block_tomb,
        0xFF07140E.toInt() to 0xFF030A07.toInt(), 0xFF0C2218.toInt() to 0xFF1E5234.toInt(),
    ),
    Act.STRONGMAN to Look(
        R.string.act_strongman, R.string.tip_strongman,
        R.drawable.sky_strongman, R.drawable.moon_strongman, 0x78FFB03C, R.drawable.fair_far_strongman, R.drawable.fair_near_strongman, R.drawable.block_low,
        0xFF241006.toInt() to 0xFF120803.toInt(), 0xFF3A1808.toInt() to 0xFF7A3410.toInt(),
    ),
    Act.BIG_TOP to Look(
        R.string.act_big_top, R.string.tip_big_top,
        R.drawable.sky_big_top, null, 0, R.drawable.fair_far_big_top, R.drawable.fair_near_big_top, R.drawable.block_pedestal,
        0xFF2E1A0C.toInt() to 0xFF1A0E06.toInt(), 0xFF3E2410.toInt() to 0xFF6E451E.toInt(),
    ),
    Act.RINGMASTER to Look(
        R.string.act_ringmaster, R.string.tip_ringmaster,
        R.drawable.sky_ringmaster, R.drawable.moon_ringmaster, 0x78FF3A1C, R.drawable.fair_far_ringmaster, R.drawable.fair_near_ringmaster, R.drawable.block_low,
        0xFF2A0204.toInt() to 0xFF140102.toInt(), 0xFF4E0408.toInt() to 0xFF96101A.toInt(),
    ),
)

val Act.look get() = LOOKS.getValue(this)

/** I, II, III and so on. */
val Act.numeral get() = listOf("I", "II", "III", "IV", "V", "VI")[ordinal]

/** What the goat wears. The first is free, the others cost tickets. */
enum class Costume(val price: Int, @param:StringRes val title: Int, @param:DrawableRes val sheet: Int, @param:DrawableRes val portrait: Int) {
    RINGLEADER(0, R.string.costume_ringleader, R.drawable.goat, R.drawable.goat_menu),
    JESTER(40, R.string.costume_jester, R.drawable.goat_jester, R.drawable.goat_menu_jester),
    CLOWN(80, R.string.costume_clown, R.drawable.goat_clown, R.drawable.goat_menu_clown),
    BONES(120, R.string.costume_bones, R.drawable.goat_bones, R.drawable.goat_menu_bones),
    FORTUNE(180, R.string.costume_fortune, R.drawable.goat_fortune, R.drawable.goat_menu_fortune),
    KING(300, R.string.costume_king, R.drawable.goat_king, R.drawable.goat_menu_king);

    companion object {
        fun named(name: String?) = entries.find { it.name == name } ?: RINGLEADER
    }
}

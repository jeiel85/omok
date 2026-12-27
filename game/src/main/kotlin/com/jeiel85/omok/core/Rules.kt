package com.jeiel85.omok.core

/** Every number that decides how a duel goes. */
object Rules {
    /** The board is so many places wide and high. */
    const val N = 9
    const val LIFE = 20
    /** Life that comes back after a duel. */
    const val REST = 4
    const val HAND = 3
    /** I put down so many stones in a turn. */
    const val MOVES = 2
    const val OFFERS = 3
    const val PLAIN = 7
    /** What a row of so many stones does. */
    fun strike(length: Int) = when { length <= 4 -> 4; length == 5 -> 5; length == 6 -> 8; length == 7 -> 12; else -> 18 }
    const val FIRE = 3
    const val JADE = 3
    /** A row more for each that hit before it without being hit in between: so much more. */
    const val STREAK = 1
    const val MOST_STREAK = 5
    const val TEA = 8
    /** Three in a stretch give so much spirit, four so much; so much of it is another turn. */
    const val THREE = 1
    const val FOUR = 2
    const val SPIRIT = 6
    /** What a climb brings for the climbs to come. */
    fun coins(beaten: Int, dealt: Int, book: Int) = ((beaten * 7 + dealt / 6) * (1 + .2f * book)).toInt()
}

/** What a stone can do. */
enum class Stone {
    PLAIN,
    /** Another turn. */ TWICE,
    /** The stones of the other beside it are gone. */ BOMB,
    /** The best stone of the other around it changes sides. */ THIEF,
    /** Pushes the stones of the other around it away by one. */ WIND,
    /** A row with it does twice as much. */ GOLD,
    /** A row with it does more. */ FIRE,
    /** A row with it gives life back. */ JADE,
    /** One more is put down on the opposite place of the board. */ MIRROR,
    /** After the other's turn, another one grows beside it. */ SEED,
    /** A row with it needs one stone less. */ RAINBOW,
    /** Can be put on a stone of the other. */ SHADOW;
    companion object { val special = entries.drop(1); /** Those that can be had from the first run on. */ val known = listOf(TWICE, BOMB, FIRE, GOLD, WIND) }
}

/** Whom one meets on the way up, in this order; after the last it begins again, harder. `wit`: how seldom it overlooks what is about to happen. `every`: its trick comes in every so many turns. */
enum class Foe(val life: Int, val hit: Int, val wit: Float, val every: Int, /** How many stones it puts down in a turn. */ val moves: Int = 1) {
    RABBIT(8, 5, .40f, 0), TOAD(14, 6, .55f, 2), MAGPIE(20, 6, .68f, 2), TURTLE(24, 7, .78f, 0), DEER(32, 7, .85f, 2), TIGER(40, 7, .72f, 2, 2), FOX(48, 8, .79f, 2, 2), GOBLIN(58, 8, .85f, 3, 2),
    HAETAE(70, 9, .90f, 2, 2), DRAGON(84, 10, .94f, 3, 2), SAGE(100, 11, .98f, 0, 2);
}

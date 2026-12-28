package com.beardedgoat.sidescrollersprint

import org.json.JSONObject

/**
 * The scores that still have to go to the leaderboard. They wait here while the phone is offline,
 * the best one for each stage name. [load] and [save] keep them between runs of the app.
 */
class Unsent(private val load: () -> String?, private val save: (String) -> Unit) {

    @Synchronized fun add(name: String, score: Int) {
        val all = all()
        if (score > all.optInt(name)) save(all.put(name, score).toString())
    }

    @Synchronized operator fun contains(name: String) = all().has(name)

    /**
     * Sends everything, and returns the names that turn out to belong to somebody else. Blocks. When
     * it can't, it throws an IOException, and what is left waits for the next time.
     */
    fun send(leaderboard: Leaderboard): Set<String> {
        val taken = mutableSetOf<String>()
        val waiting = synchronized(this) { all() }
        for (name in waiting.keys()) {
            val score = waiting.getInt(name)
            try {
                leaderboard.submit(name, score)
            } catch (e: Leaderboard.NameTaken) {
                taken += name
            }
            remove(name, score)
        }
        return taken
    }

    /** Unless a better score was added in the meantime. */
    @Synchronized private fun remove(name: String, score: Int) {
        val all = all()
        if (all.optInt(name) == score) save(all.apply { remove(name) }.toString())
    }

    private fun all() = JSONObject(load() ?: "{}")
}

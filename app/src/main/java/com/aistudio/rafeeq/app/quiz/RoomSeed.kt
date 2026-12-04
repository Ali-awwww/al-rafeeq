package com.aistudio.rafeeq.app.quiz

/**
 * Shared-seed randomness for friend rooms (experience rule S6: anything
 * that must match between two players is derived from shared state — the
 * room code — never from local randomness).
 *
 * Written fresh for Al-Rafiq. Values carried over as knowledge: the
 * mulberry32 generator and the `roomSeed(code) + round * 7919` tie-break
 * seed. Both players feed the same room code and round, so both draw the
 * same questions in the same order — including the tie-break question.
 */

/** FNV-1a 32-bit hash of the room code (case-insensitive, trimmed). */
fun roomSeed(code: String): Int {
    var hash = -0x7ee3623b // 2166136261 as signed Int
    for (ch in code.trim().uppercase()) {
        hash = hash xor ch.code
        hash *= 0x01000193
    }
    return hash
}

/** Small deterministic PRNG (mulberry32). */
class Mulberry32(seed: Int) {
    private var state: UInt = seed.toUInt()

    fun nextUInt(): UInt {
        state = state + 0x6D2B79F5u
        var z = state
        z = (z xor (z shr 15)) * (z or 1u)
        z = z xor (z + ((z xor (z shr 7)) * (z or 61u)))
        return z xor (z shr 14)
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        return (nextUInt() % bound.toUInt()).toInt()
    }

    fun nextDouble(): Double = nextUInt().toDouble() / 4294967296.0
}

object RoomSeed {

    /**
     * Deterministic shuffled order of question indices for a room round.
     * Same [roomCode] + [round] → same order on both devices.
     */
    fun questionOrder(roomCode: String, round: Int, totalQuestions: Int, count: Int): List<Int> {
        require(totalQuestions > 0) { "no questions available" }
        require(count in 1..totalQuestions) { "count out of range" }
        val rng = Mulberry32(roomSeed(roomCode) + round * 7919)
        val indices = (0 until totalQuestions).toMutableList()
        for (i in indices.size - 1 downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = indices[i]
            indices[i] = indices[j]
            indices[j] = tmp
        }
        return indices.take(count)
    }

    /**
     * The shared tie-break question index for a round. It NEVER repeats
     * a question already asked in the round: it draws from a separate
     * RNG stream (different seed) and returns the first index not in
     * [asked]. When every question was already asked ([asked] covers
     * the whole pool) there is nothing new to draw, so it returns the
     * last asked index — documented, and the UI must say so.
     */
    fun tiebreakIndex(
        roomCode: String,
        round: Int,
        totalQuestions: Int,
        asked: List<Int> = emptyList(),
    ): Int {
        require(totalQuestions > 0) { "no questions available" }
        if (asked.size >= totalQuestions) return asked.last()
        val rng = Mulberry32(roomSeed(roomCode) + round * 7919 + 1_000_003)
        val askedSet = asked.toSet()
        repeat(totalQuestions) {
            val candidate = rng.nextInt(totalQuestions)
            if (candidate !in askedSet) return candidate
        }
        return (0 until totalQuestions).first { it !in askedSet }
    }

    /** A 6-letter room code from the allowed alphabet (no confusing chars). */
    fun newRoomCode(random: java.util.Random = java.util.Random()): String {
        val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        return (1..6).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
    }
}

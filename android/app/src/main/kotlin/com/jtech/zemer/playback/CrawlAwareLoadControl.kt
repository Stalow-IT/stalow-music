package com.jtech.zemer.playback


/**
 * Stalow: when the sound keeps running dry (the connection brings less than real time), wait for a longer stretch
 * before playing again. A playback report showed a stream arriving at ~10 kbit/s for a 68 kbit/s audio track: the
 * player resumed after every 2 s of audio, so the listener heard 2 s, then 15 s of silence, again and again.
 * After [rebuffersToHold] rebuffers within [windowMs], a rebuffer waits for [holdBufferUs] of audio instead: the
 * same total wait, in fewer and longer pieces that can be followed. Pure, so it is unit-tested.
 * Seeks are not counted (media3 reports them as not rebuffering), and the end of an item is never held back:
 * the player starts a fully buffered item without asking the load control.
 */
class CrawlRebufferPolicy(
    private val windowMs: Long = 90_000,
    private val rebuffersToHold: Int = 2,
    private val holdBufferUs: Long = 15_000_000,
) {
    private val rebufferStarts = ArrayDeque<Long>()
    private var inRebuffer = false

    /** Whether playback may start now; [defaultSays] is the normal load control's answer. */
    fun shouldStart(rebuffering: Boolean, bufferedUs: Long, defaultSays: Boolean, nowMs: Long): Boolean {
        if (!rebuffering) {
            inRebuffer = false
            return defaultSays
        }
        if (!inRebuffer) {
            inRebuffer = true
            rebufferStarts.addLast(nowMs)
        }
        while (rebufferStarts.isNotEmpty() && nowMs - rebufferStarts.first() > windowMs) rebufferStarts.removeFirst()
        val start = defaultSays && (rebufferStarts.size < rebuffersToHold || bufferedUs >= holdBufferUs)
        if (start) inRebuffer = false
        return start
    }
}

// Not wired into the player yet. A `LoadControl by delegate` wrapper crashed 1.23 on every launch: Kotlin does not
// forward media3's Java default methods, whose bodies throw "not implemented" (getBackBufferDurationUs, from
// ExoPlayer's constructor). A wrapper must override every LoadControl method explicitly before it is used.

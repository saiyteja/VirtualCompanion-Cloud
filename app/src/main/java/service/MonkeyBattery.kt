package com.example.virtualcompanion.service

/** What has happened to the battery of the phone, as far as the monkey answers to it. */
enum class BatteryEvent(
    /** The charger was put in or taken out. Only then the small picture of the battery is shown. */
    val isCable: Boolean = false
) {
    PLUGGED_IN(isCable = true),

    /** Plugged in after the battery was nearly empty. */
    RELIEVED(isCable = true),
    FULL,
    UNPLUGGED(isCable = true),
    LOW,
    VERY_LOW
}

/** What the monkey does about a [BatteryEvent]. */
enum class BatteryAnswer {
    /** It has no time now; ask again. */
    LATER,

    /** It sleeps, dances or was told to stay on the wall: only the small picture of the battery is shown. */
    QUIET,
    MOVE
}

/** What Android says about the battery. */
data class BatteryReading(val percent: Int, val isPlugged: Boolean)

/**
 * Turns the readings of the battery into events. Each of them comes only once: a low battery is told again only after it
 * has been charged well above that level, a full one again only after the next plugging in. Nothing is ever repeated as a
 * reminder.
 */
class MonkeyBattery(
    /** What it still knew the last time, see [saved]. */
    memory: Int = UNKNOWN,
    private val onChanged: (Int) -> Unit = {}
) {
    companion object {
        const val UNKNOWN = -1
        const val LOW_PERCENT = 20
        const val VERY_LOW_PERCENT = 10

        /** Charged above these levels, a low battery counts as a new event the next time. */
        private const val LOW_OVER = 25
        private const val VERY_LOW_OVER = 15
        private const val FULL_PERCENT = 100

        /** A loose cable goes on and off; only what lasts this long counts. */
        private const val SETTLE_SEC = 1.2f

        /** When the monkey has no time for so long, plugging in or out is no news any more. */
        private const val OLD_NEWS_SEC = 90f

        private const val PLUGGED = 1
        private const val TOLD_LOW = 2
        private const val TOLD_VERY_LOW = 4
        private const val TOLD_FULL = 8
    }

    /** The switch on the settings page. While it is off, the changes are followed, but nothing is told. */
    var isOn: Boolean = true

    var percent: Int = -1
        private set

    var isPlugged = memory != UNKNOWN && memory and PLUGGED != 0
        private set
    private var toldLow = memory != UNKNOWN && memory and TOLD_LOW != 0
    private var toldVeryLow = memory != UNKNOWN && memory and TOLD_VERY_LOW != 0
    private var toldFull = memory != UNKNOWN && memory and TOLD_FULL != 0

    /** The very first start: a phone that is full already is nothing to celebrate. */
    private var isNew = memory == UNKNOWN
    private var reading: BatteryReading? = null
    private var settleSec = 0f

    /** The first reading after a long time only shows how things are; what happened meanwhile is no news. */
    private var isSilent = true
    private var cable: BatteryEvent? = null
    private var cableSec = 0f

    private val isKnown: Boolean
        get() = percent >= 0

    /** To be kept until the next start. */
    val saved: Int
        get() = (if (isPlugged) PLUGGED else 0) or (if (toldLow) TOLD_LOW else 0) or
                (if (toldVeryLow) TOLD_VERY_LOW else 0) or (if (toldFull) TOLD_FULL else 0)

    /** The cable is in and there is still something to charge. */
    val isCharging: Boolean
        get() = isOn && isKnown && isPlugged && percent < FULL_PERCENT

    /** So little is left that the monkey looks tired. */
    val isTired: Boolean
        get() = isOn && isKnown && !isPlugged && percent <= VERY_LOW_PERCENT

    /** The monkey was not to be seen. After a short time a cable that was plugged in or out meanwhile is still news. */
    fun onSeenAgain(awaySec: Float) {
        reading = null
        cable = null
        isSilent = awaySec > OLD_NEWS_SEC
    }

    fun onReading(now: BatteryReading) {
        val first = reading == null
        if (!first && now.isPlugged != reading?.isPlugged) settleSec = 0f
        reading = now
        if (!first) return
        if (isSilent) setPlugged(now.isPlugged)
        // what was already so when it came, needs no time to settle
        settleSec = SETTLE_SEC
        follow()
    }

    fun step(dt: Float) {
        settleSec += dt
        cableSec += dt
        if (cableSec > OLD_NEWS_SEC) cable = null
        follow()
    }

    private fun follow() {
        val now = reading ?: return
        val before = saved
        val wasTired = isTired
        // until it is clear what the cable does, everything stays as it was
        if (now.isPlugged != isPlugged && settleSec < SETTLE_SEC) return
        percent = now.percent
        if (now.isPlugged != isPlugged) {
            setPlugged(now.isPlugged)
            val news = when {
                !isPlugged -> BatteryEvent.UNPLUGGED
                wasTired -> BatteryEvent.RELIEVED
                else -> BatteryEvent.PLUGGED_IN
            }
            // in and out again before the monkey had time for it: nothing has happened
            cable = if (cable != null || !isOn) null else news
            cableSec = 0f
            // the joy about the cable is enough
            if (isPlugged && percent >= FULL_PERCENT) toldFull = true
        }
        if (isNew) {
            isNew = false
            if (isPlugged && percent >= FULL_PERCENT) toldFull = true
        }
        if (percent > LOW_OVER) toldLow = false
        if (percent > VERY_LOW_OVER) toldVeryLow = false
        if (saved != before) onChanged(saved)
    }

    private fun setPlugged(plugged: Boolean) {
        if (plugged != isPlugged) toldFull = false
        isPlugged = plugged
    }

    /** What the monkey should answer to now. It stays the same until [onTold], or until it is not true any more. */
    val event: BatteryEvent?
        get() = when {
            !isOn || !isKnown -> null
            cable != null -> cable
            isPlugged -> if (percent >= FULL_PERCENT && !toldFull) BatteryEvent.FULL else null
            percent <= VERY_LOW_PERCENT && !toldVeryLow -> BatteryEvent.VERY_LOW
            percent <= LOW_PERCENT && !toldLow -> BatteryEvent.LOW
            else -> null
        }

    /** The monkey has answered to it. */
    fun onTold(event: BatteryEvent) {
        when (event) {
            BatteryEvent.PLUGGED_IN, BatteryEvent.RELIEVED, BatteryEvent.UNPLUGGED -> cable = null
            BatteryEvent.FULL -> toldFull = true
            BatteryEvent.LOW -> toldLow = true
            BatteryEvent.VERY_LOW -> {
                toldLow = true
                toldVeryLow = true
            }
        }
        onChanged(saved)
    }

    /** For testing: this happens now, whatever has been told already. */
    fun pretend(now: BatteryReading, event: BatteryEvent) {
        val wasTired = isTired
        reading = now
        percent = now.percent
        settleSec = SETTLE_SEC
        isPlugged = now.isPlugged
        isNew = false
        cable = null
        cableSec = 0f
        toldFull = event != BatteryEvent.FULL
        toldLow = event != BatteryEvent.LOW
        toldVeryLow = event != BatteryEvent.VERY_LOW
        if (event == BatteryEvent.PLUGGED_IN || event == BatteryEvent.UNPLUGGED) {
            cable = if (wasTired && event == BatteryEvent.PLUGGED_IN) BatteryEvent.RELIEVED else event
        }
        onChanged(saved)
    }
}

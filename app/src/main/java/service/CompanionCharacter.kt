package com.example.virtualcompanion.service

/** What a character does by itself and how it answers to the user. The service and the touch code only know this. */
internal interface CompanionCharacter {

    /** True while a reaction runs that must not be disturbed by dragging, pinching or the menu. */
    val isBusy: Boolean

    /** True if the character may walk on under a resting finger. */
    val movesWhileTouched: Boolean

    /** Sets the first position. Called before the window is on the screen; windows that belong behind it go first. */
    fun prepare()

    /**
     * The user can see the character from now on: life begins or goes on. At the first sight after an unlock [awayMs] is
     * the time for which the phone was locked, else it is null.
     */
    fun onShown(awayMs: Long?)

    /** Nobody can see the character: it pauses, and its extra windows (menu, bubble, effects) go away. */
    fun onHidden()

    /** Ends everything and removes all extra windows. The character cannot be used again. */
    fun stop()

    /** A finger comes down on the character's window, at [x], [y] in pixels of the window. */
    fun onTouchDown(x: Float, y: Float) = Unit

    /**
     * The finger moves; it is now [wayPx] away from where it came down on the screen. Returns true if it only rubs the
     * character, false if it may pick the character up.
     */
    fun onRub(x: Float, y: Float, wayPx: Float): Boolean = false

    /** The finger is gone, whatever it has done. */
    fun onTouchEnd() = Unit

    /** The finger was lifted. A second tap may still follow. */
    fun onTap()

    /** It was a single tap for sure. */
    fun onSingleTap()
    fun onDoubleTap()
    fun onLongPress()
    fun onDragStart()
    fun onDragEnd()

    /**
     * There is something to say about the screen time; the character says it as soon as it has time. Null takes it back.
     * [isVisiting] means that it has only appeared for this and goes away again afterwards.
     */
    fun remind(reminder: Reminder?, isVisiting: Boolean) = Unit

    /** The user changed the size by pinching; position and size are already in the window parameters. */
    fun onResized()
}

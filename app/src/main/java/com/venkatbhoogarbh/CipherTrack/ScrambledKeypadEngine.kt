package com.venkatbhoogarbh.CipherTrack

/**
 * Engine responsible for managing a randomized keypad layout for secure PIN entry.
 * Follows Clean Architecture principles by keeping UI-independent logic separate.
 */
class ScrambledKeypadEngine {

    // Internal storage for the current shuffled digits
    private var _shuffledDigits: MutableList<Char> = mutableListOf()

    /**
     * Internal state variable to lock or freeze the current shuffled layout.
     * When true, calls to generateLayout() will be ignored to maintain consistency
     * across screens (e.g., between PIN Setup and PIN Confirmation).
     */
    var isLocked: Boolean = false

    init {
        // Initial shuffle on creation
        resetAndReshuffle()
    }

    /**
     * Generates a new layout.
     *
     * @param digits The digits to use.
     * @param shuffle Whether to randomize the digits.
     */
    fun generateLayout(digits: List<Char> = ('0'..'9').toList(), shuffle: Boolean = true) {
        if (isLocked) return
        
        val list = if (shuffle) {
            digits.shuffled()
        } else {
            // Standard order: 1-9, then 0
            ('1'..'9').toList() + '0'
        }
        _shuffledDigits = list.toMutableList()
    }

    /**
     * Organizes the current digits into a 4-row grid structure.
     *
     * Layout structure:
     * - Row 1: 3 numbers
     * - Row 2: 3 numbers
     * - Row 3: 3 numbers
     * - Row 4: 1 number (centered digit)
     *
     * @return A list of lists, where each inner list represents a row of digits.
     */
    fun getLayout(): List<List<Char>> {
        if (_shuffledDigits.isEmpty()) return emptyList()

        return listOf(
            _shuffledDigits.subList(0, 3),   // Row 1: First 3
            _shuffledDigits.subList(3, 6),   // Row 2: Next 3
            _shuffledDigits.subList(6, 9),   // Row 3: Next 3
            _shuffledDigits.subList(9, 10)  // Row 4: Final 1
        )
    }

    /**
     * Resets the engine by unlocking the layout and generating a fresh shuffle.
     * Should be called on app restarts or when a new login session begins.
     *
     * @param shuffle Whether to randomize the digits.
     */
    fun resetAndReshuffle(shuffle: Boolean = true) {
        isLocked = false
        generateLayout(shuffle = shuffle)
    }
}

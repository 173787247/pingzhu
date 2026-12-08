package tw.pingzhu.ime

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.WindowManager
import android.util.Log
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.util.concurrent.Executors

/**
 * The Android input method.
 *
 * The decoding is not here: every key goes to the shared Rust core, so this
 * class is only the Android half — turning touches into keys, and engine output
 * into committed text.
 */
class PingZhuImeService : InputMethodService() {

    private var engine: Engine? = null
    private var keyboard: KeyboardView? = null
    private var candidates: CandidateBar? = null
    private var associations: AssociationBar? = null

    /** 上一次送出的词。联想只问「它后面接什么」，引擎不知道「上一个词」是什么。 */
    private var lastCommitted: String = ""

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** True while the English keyboard is showing instead of Bopomofo. */
    private var englishMode = false

    override fun onCreate() {
        super.onCreate()

        /*
         * The input method window spans the screen, and the keyboard sits at the
         * bottom of it.
         *
         * The default is a window that wraps its content, and that is what broke
         * this: the window is probed before the engine has produced any keys, so
         * it wraps to zero — and every measurement afterwards is `AT_MOST 0`, so
         * a keyboard that arrives a moment later has nowhere to be drawn. The
         * window reports itself shown, has a surface, and composites nothing.
         *
         * Gboard's window is `fillxfill` for the same reason. The dump makes the
         * difference visible in one line:
         *
         *     ours:   mAttrs={(0,0)(fillxwrap)
         *     Gboard: mAttrs={(0,0)(fillxfill)
         */
        // `window` here is the input method's Dialog (a SoftInputWindow); the
        // layout parameters live on the Window inside it. Two "window"s because
        // they are two different things.
        //
        // Full screen, and everything the input method draws places itself at the
        // bottom of it (see onCreateInputView): the candidate row, then the
        // keyboard. Letting the window wrap instead moved the keyboard to the top
        // of the display, because the framework's own candidate area sits above
        // the input frame and a wrapped window is placed from that frame down.
        // Loading the 6 MB language model takes a moment; doing it here rather
        // than on the first keystroke means the first keystroke is not the one
        // that waits.
        worker.execute { loadEngine() }
    }

    private fun loadEngine() {
        // Wrapped, because an exception thrown inside an Executor task is
        // swallowed: the thread dies, the callback never runs, and the keyboard
        // simply never appears — with nothing in logcat and nothing on screen.
        // That is the exact failure mode this project keeps having to dig out of
        // its Windows shell, and it is cheaper to prevent than to find.
        val created = try {
            val dataDir = ensureData()
            if (dataDir == null) {
                Log.e(TAG, "the language model is missing from the APK — this is a build error")
                null
            } else {
                // The layout is fixed when the engine is built (the decoder is
                // shaped around it), so this is read here and applied on the next
                // start — the settings screen says so.
                Engine.create(
                    dataDir.absolutePath,
                    prefs().getString(KEY_LAYOUT, "standard") ?: "standard",
                ).also {
                    if (it == null) Log.e(TAG, "the engine refused ${dataDir.absolutePath}")
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "the engine failed to start", t)
            null
        }
        main.post { onEngineReady(created) }
    }

    private fun report(message: String) {
        Log.i(TAG, message)
    }

    private fun onEngineReady(created: Engine?) {
        engine = created
        if (created == null) {
            keyboard?.visibility = View.GONE
            candidates?.show("", getString(R.string.engine_missing), emptyList(), true)
            return
        }
        created.loadUserDictionary(userDictionary().absolutePath)
        /* 接续表载入。文件由 build.gradle.kts 的 copyEngineData 拷进 assets，
         * 再由 dataDir() 抽到磁盘。没有它联想不出现，引擎照常工作。 */
        runCatching {
            /* `dataDir` 在这里会解析成 `Context.getDataDir()` —— Android 自带的那个，
             * 指向 `/data/user/0/<包名>`，而数据抽在 `filesDir/data` 下面。编得过，
             * 但路径是错的，表现是 ENOENT。 */
            val tsv = File(File(filesDir, "data"), "bigram.tsv").readText()
            val rows = created.loadAssociations(tsv)
            report("associations: $rows rows")
        }.onFailure { report("associations: not loaded (${it.message})") }
        created.setOutputScript(prefs().getString(KEY_SCRIPT, "traditional") ?: "traditional")
        buildKeyboard()
        // The engine's own rows, not `keyboardRows`: that field is filled by
        // buildKeyboard(), which needs the input view, and openEngine() runs before
        // the view exists. So this line reported "0 keys" for as long as it has
        // existed — a diagnostic that is always zero teaches people to ignore it.
        // Count the labelled cells, not the grid: a layout may leave cells empty
        // (許氏 has no digit row), and those are dropped before drawing, so the
        // raw count would overstate the board by one row on those layouts.
        val keyCount = Engine.keyboardRows(layoutInUse).sumOf { row ->
            row.count { (_, label) -> label.isNotEmpty() }
        }
        report("engine ready: $keyCount keys, " +
            "${created.outputScript()} output; native layout payload = " +
            "${Engine.rawKeyboardLabels(layoutInUse).length} chars")
        refresh()
    }

    // ------------------------------------------------------------------- data

    /**
     * Copies the language model out of the APK on first run.
     *
     * The engine reads its files by path, and an asset inside an APK has no
     * path — so it has to land on the filesystem once. Returns null if the model
     * is missing, which is a build error rather than something to paper over:
     * an input method that silently types nothing is worse than one that says it
     * cannot start.
     */
    /**
     * The data directory the engine is created against.
     *
     * The two model files are required and are re-extracted whenever either is
     * missing. `shortcuts.tsv` is different in two ways: it is optional, and the
     * user is meant to edit it. So it is extracted only when absent — never
     * overwritten — and a failure to read it from the APK is not an error.
     *
     * Leaving it out entirely is what made the phrase table dead on Android: the
     * APK carried `assets/shortcuts.tsv` since 0.10.10 and the engine looks for it
     * in this directory, but nothing ever copied it there.
     */
    private fun ensureData(): File? {
        val target = File(filesDir, "data")
        val model = File(target, "bopomofo-lm.tsv")
        val conversion = File(target, "ts-conversion.tsv")
        if (model.exists() && conversion.exists()) {
            extractIfMissing(target, "shortcuts.tsv")
            /* 接续表也要抽。漏了这一行，「数据在但联想不出现」，而日志里什么都看不到
             * —— 这个形状在这个仓库里已经出现过很多次：加数据文件时总会漏一处。 */
            extractIfMissing(target, "bigram.tsv")
            return target
        }

        target.mkdirs()
        return try {
            extractIfMissing(target, "bopomofo-lm.tsv")
            extractIfMissing(target, "ts-conversion.tsv")
            extractIfMissing(target, "shortcuts.tsv")
            extractIfMissing(target, "bigram.tsv")
            target
        } catch (e: Exception) {
            null
        }
    }

    /// Copies one asset into `target` unless the file is already there.
    ///
    /// Missing from the APK is not an error: a build without the phrase table is a
    /// working input method with no phrases.
    private fun extractIfMissing(target: File, name: String) {
        val destination = File(target, name)
        if (destination.exists()) return
        try {
            assets.open(name).use { input ->
                destination.outputStream().use { input.copyTo(it) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "no $name in the APK (optional): ${e.message}")
        }
    }

    private fun userDictionary() = File(filesDir, "pingzhu-userdict.txt")

    private fun prefs() = getSharedPreferences("pingzhu", Context.MODE_PRIVATE)

    /// The layout the engine was built with. Read from the same preference the
    /// engine is created from, so the drawn board and the decoder cannot disagree —
    /// which they did while the board was hardcoded to standard.
    private val layoutInUse: String
        get() = prefs().getString(KEY_LAYOUT, "standard") ?: "standard"

    // ------------------------------------------------------------------- views

    override fun onCreateInputView(): View {
        /*
         * Fills the window, falling back to the display when the window says it
         * has no height.
         *
         * The input view is probed before the window has been sized, and that
         * probe carries `AT_MOST 0`. A view that honours it reports zero, the
         * window then really is zero, and the next probe is zero again — the
         * keyboard is measured correctly the whole time and never gets a pixel.
         * The limit is the thing being computed, so it cannot also be the answer.
         */
        val root = object : FrameLayout(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val width = MeasureSpec.getSize(widthMeasureSpec)
                val limit = MeasureSpec.getSize(heightMeasureSpec)
                val height = if (limit > 0) limit else resources.displayMetrics.heightPixels
                setMeasuredDimension(width, height)
                val childWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
                val childHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                for (index in 0 until childCount) {
                    getChildAt(index).measure(childWidth, childHeight)
                }
            }
        }
        val board = KeyboardView(this)
        board.onKey = { key -> onKeyPressed(key) }
        keyboard = board

        /*
         * The candidate row is part of this view, not of onCreateCandidatesView.
         *
         * The framework owns that other area and shows it only when it decides the
         * window has room, which this one never did: the row measured correctly,
         * stayed VISIBLE, and reported `isShown=false` (1080x551, `vis=VISIBLE`,
         * attached, never displayed) for as long as it was the framework's to
         * place. Here it is ours to place, and it goes where a candidate row
         * belongs: directly above the keyboard. A column at the bottom of the
         * window gives both of them their natural heights and no more.
         */
        val bar = CandidateBar(this)
        bar.onSelect = { index -> selectCandidate(index) }
        bar.visibility = View.GONE
        candidates = bar

        val assoc = AssociationBar(this)
        assoc.onSelect = { index -> acceptAssociation(index) }
        assoc.visibility = View.GONE
        associations = assoc

        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.addView(
            bar,
            LinearLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        /* 联想栏在候选栏下面、键盘上面。漏了这一句它就不会出现 —— 创建了、回调也设了、
         * `visibility` 也能变成 VISIBLE，但它从来没有被放进视图树。 */
        column.addView(
            assoc,
            LinearLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        column.addView(
            board,
            LinearLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        // Bottom-aligned: the window is the whole screen, so the column has to
        // say where in it the input method belongs.
        root.addView(
            column,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            ),
        )
        if (engine != null) buildKeyboard()
        // Logged after layout so the parent's decision is visible: a keyboard
        // that measures correctly inside a parent that measured to nothing looks
        // exactly like a keyboard that never drew.
        root.post {
            report(
                "input view: root=${root.width}x${root.height}" +
                    " shown=${root.isShown} vis=${root.visibility}" +
                    " | keyboard=${board.width}x${board.height}" +
                    " shown=${board.isShown} vis=${board.visibility}" +
                    " | windowShown=${isInputViewShown}",
            )
        }
        return root
    }

    /**
     * Where the application's content really starts.
     *
     * The input view is the whole screen (see onCreateInputView's onMeasure), so the
     * framework's default — content starts where the input view starts — puts it at
     * the very top. The application's window is then zero pixels tall and draws
     * nothing: you type into a field you cannot see, and only the candidate row
     * tells you anything. It starts where the input method's own drawing starts.
     */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val anchor = listOfNotNull(
            candidates?.takeIf { it.isShown },
            keyboard,
        ).filter { it.isAttachedToWindow }.minByOrNull { view ->
            val location = IntArray(2)
            view.getLocationOnScreen(location)
            location[1]
        } ?: return
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        if (location[1] <= 0) return
        outInsets.contentTopInsets = location[1]
        outInsets.visibleTopInsets = location[1]
    }

    /** All rows are [row][column]. */
    private val keyboardRows = mutableListOf<List<KeyboardView.Key>>()

    /**
     * Whether the punctuation page is up instead of the Bopomofo board.
     *
     * It is a mode rather than a key that inserts one glyph, because a phone has no
     * Shift: on a desktop `Shift+,` reaches the application as a comma, and there is
     * no equivalent gesture here.
     */
    private var symbolsShown = false

    private fun buildKeyboard() {
        val board = keyboard ?: return
        if (englishMode) {
            board.setKeys(QWERTY_ROWS)
            board.simplified = false
            return
        }
        if (symbolsShown) {
            keyboardRows.clear()
            keyboardRows.addAll(symbolRows())
            board.setKeys(keyboardRows)
            board.simplified = engine?.outputScript() == "simplified"
            return
        }

        val rows = Engine.keyboardRows(layoutInUse).map { row ->
            row.mapNotNull { (key, label) ->
                if (label.isEmpty()) null else KeyboardView.Key(key, label)
            }
        }.filter { it.isNotEmpty() }

        // The bottom row is ours, not the engine's: these are actions rather
        // than readings, and no Bopomofo layout has an opinion about them.
        val scriptKey = KeyboardView.Key(
            key = ' ',
            label = "",
            weight = 1.4f,
            function = KeyboardView.Key.Function.Script,
        )
        val bottom = listOf(
            scriptKey,
            KeyboardView.Key(
                '符', "符", weight = 1.4f,
                function = KeyboardView.Key.Function.Symbols,
            ),
            KeyboardView.Key(' ', "空白", weight = 4f, function = KeyboardView.Key.Function.Space),
            /*
             * The browsing key. A phone board has no arrow keys, so the job the
             * desktop shells give the down arrow — open the list, then move on
             * ten — needs a key of its own, or nothing past the first ten
             * candidates can be reached. The character is the one the router has
             * always read as a down arrow (Router.kt).
             */
            KeyboardView.Key('\u000b', "▼", weight = 1.2f),
            KeyboardView.Key(
                '\b', "⌫", weight = 1.4f,
                function = KeyboardView.Key.Function.Backspace,
            ),
            KeyboardView.Key(
                '\n', "↵", weight = 1.4f,
                function = KeyboardView.Key.Function.Enter,
            ),
        )
        keyboardRows.clear()
        keyboardRows.addAll(rows)
        keyboardRows.add(bottom)
        board.setKeys(keyboardRows)
        board.simplified = engine?.outputScript() == "simplified"
        if (rows.isEmpty()) {
            report("the engine produced no keyboard rows")
        }
    }

    // ------------------------------------------------------------------- input

    /** The punctuation page: the shared table, plus the keys needed to leave it. */
    private fun symbolRows(): List<List<KeyboardView.Key>> {
        val rows = Engine.symbolRows().map { row ->
            row.map { KeyboardView.Key(it[0], it) }
        }.toMutableList()
        rows.add(
            listOf(
                KeyboardView.Key(
                    '符', "符", weight = 1.4f,
                    function = KeyboardView.Key.Function.Symbols,
                ),
                KeyboardView.Key(' ', "空白", weight = 4f, function = KeyboardView.Key.Function.Space),
                KeyboardView.Key(
                    '\b', "⌫", weight = 1.4f,
                    function = KeyboardView.Key.Function.Backspace,
                ),
                KeyboardView.Key('\n', "↵", weight = 1.4f, function = KeyboardView.Key.Function.Enter),
            ),
        )
        return rows
    }

    private fun onKeyPressed(key: KeyboardView.Key) {
        when (key.function) {
            KeyboardView.Key.Function.Script -> toggleScript()
            KeyboardView.Key.Function.Symbols -> {
                symbolsShown = !symbolsShown
                buildKeyboard()
            }
            KeyboardView.Key.Function.Space -> handleKey(' ')
            KeyboardView.Key.Function.Backspace -> handleKey('\b')
            KeyboardView.Key.Function.Enter -> handleKey('\n')
            KeyboardView.Key.Function.None -> handleKey(key.key)
        }
    }

    private fun handleKey(ch: Char) {
        // Nothing here belongs to the input method when the English board is up,
        // so every key goes straight through. The alternative — leaving the
        // Bopomofo decoder live behind a Latin keyboard — means a phone number
        // field quietly fills with Chinese.
        if (englishMode) {
            sendKeyToApplication(ch)
            return
        }
        val engine = this.engine ?: return
        val composing = engine.isComposing()
        val windowOpen = engine.windowOpen()
        // Whether there is something to open, not whether it is already open.
        // The router's rule for opening the list is `!windowOpen &&
        // hasCandidates` (Router.kt), and computing the flag as
        // `windowOpen && …` made that rule impossible to reach: 空白 committed
        // the sentence instead of opening the list, on every keystroke, on every
        // device. Windows and macOS both hand the router a plain candidate count
        // (main.cpp `candidateCount() > 0`,
        // PingZhuInputController.swift `candidateCount > 0`) — the count does not
        // depend on the window, and neither does the engine's page.
        val hasCandidates = engine.candidates().isNotEmpty()

        when (Router.route(ch, composing, windowOpen, hasCandidates)) {
            Action.Pass -> sendKeyToApplication(ch)
            Action.Compose -> {
                if (!engine.feedKey(ch)) sendKeyToApplication(ch)
            }
            Action.Backspace -> {
                if (!engine.backspace()) sendKeyToApplication('\b')
            }
            Action.Commit -> commit()
            Action.Cancel -> {
                engine.reset()
                currentInputConnection?.setComposingText("", 0)
            }
            Action.OpenCandidates -> {
                engine.openWindow()
            }
            Action.CloseCandidates -> {
                engine.reset()
                currentInputConnection?.setComposingText("", 0)
            }
            Action.NextPage -> engine.nextPage()
            Action.SelectCandidate -> {
                // `select` returns the chosen text and commits in the same call;
                // asking the engine to commit again returns nothing. This is the
                // same mistake the touch path had, in the digit path.
                val chosen = engine.select(Router.candidateIndex(ch))
                if (chosen.isNotEmpty()) commit(chosen)
            }
            Action.PrevPage -> Unit
        }
        refresh()
    }

    /** Passes a key through when the input method has no use for it. */
    private fun sendKeyToApplication(ch: Char) {
        val connection = currentInputConnection ?: return
        when (ch) {
            '\b' -> connection.deleteSurroundingText(1, 0)
            '\n' -> connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            else -> connection.commitText(ch.toString(), 1)
        }
    }

    private fun selectCandidate(oneBased: Int) {
        val engine = this.engine ?: return
        // `select` returns the chosen text *and* clears the composition — it is
        // the commit. Asking the engine to commit afterwards returns nothing,
        // which is what this used to do: the choice was dropped and the
        // composition cleared with it. Windows and Linux already spelled it this
        // way; macOS had the same bug and is fixed alongside.
        commit(engine.select(oneBased))
        refresh()
    }

    private fun commit(text: String = engine?.commit() ?: "") {
        val engine = this.engine ?: return
        if (text.isNotEmpty()) currentInputConnection?.commitText(text, 1)
        engine.reset()
        /* 记下尾巴，让联想知道该问谁。取最后两个字就够 —— 接续表里最长的词是四个，
         * 而引擎自己会由长到短试。 */
        if (text.isNotEmpty()) {
            lastCommitted = text
            refreshAssociations()
        }
        // Learn from use: the corrections the user makes are the only training
        // signal this input method has, and losing them on an app switch would
        // make the whole feature invisible.
        worker.execute { engine.saveUserDictionary(userDictionary().absolutePath) }
    }

    /**
     * 按上次送出的词刷新联想行。
     *
     * 从最长开始试尾巴：接续表里既有单字也有词，试错了就取不到东西。引擎的
     * `suggestAfter` 只认整个词，切分在这里做。
     */
    private fun refreshAssociations() {
        val bar = associations ?: return
        val engine = this.engine ?: return
        val text = lastCommitted
        if (text.isEmpty()) {
            bar.hide()
            return
        }
        val chars = text.toList()
        for (count in minOf(4, chars.size) downTo 1) {
            val tail = chars.subList(chars.size - count, chars.size).joinToString("")
            val words = engine.suggestAfter(tail, 5)
            if (words.isNotEmpty()) {
                bar.show(words)
                return
            }
        }
        bar.hide()
    }

    /**
     * 接受第 index 个联想词（从 1 开始）：追加进文档，并把联想刷成那个词的接续。
     *
     * 这里用 `commitText` 而不是走 `commit()` —— 那一条会 `engine.reset()` 并清掉
     * 组字状态，而联想窗出现时本来就没有组字，走它只会多做一次无用功。
     */
    private fun acceptAssociation(index: Int) {
        val bar = associations ?: return
        val engine = this.engine ?: return
        val text = lastCommitted
        if (text.isEmpty()) return
        val chars = text.toList()
        for (count in minOf(4, chars.size) downTo 1) {
            val tail = chars.subList(chars.size - count, chars.size).joinToString("")
            val words = engine.suggestAfter(tail, 5)
            if (words.isNotEmpty()) {
                val word = words.getOrNull(index - 1) ?: return
                currentInputConnection?.commitText(word, 1)
                lastCommitted = word
                refreshAssociations()
                return
            }
        }
        bar.hide()
    }

    private fun toggleScript() {
        val engine = this.engine ?: return
        val next = if (engine.outputScript() == "simplified") "traditional" else "simplified"
        if (engine.setOutputScript(next)) {
            prefs().edit().putString(KEY_SCRIPT, next).apply()
            keyboard?.simplified = next == "simplified"
        }
        refresh()
    }

    /** Pushes the engine's current state into the candidate bar and the app. */
    private fun refresh() {
        val engine = this.engine ?: return
        val composing = engine.composing()
        /* 开始打下一个词就收起联想 —— 那个动作本身就说明用户在写别的了。
         * 它是一次性的提示，不是常驻面板。 */
        if (composing.isNotEmpty()) associations?.hide()
        val sentence = engine.bestSentence()
        val windowOpen = engine.windowOpen()
        val list = if (windowOpen) engine.candidates() else emptyList()

        candidates?.show(composing, sentence, list, engine.outputIsFaithful())
        // The row shows itself from the engine's state (CandidateBar.show sets
        // GONE when there is neither a composition nor a candidate), which is why
        // no framework call is needed here any more: it is a child of the input
        // view now, not a view the framework decides to display.

        // The letters being typed stay in the field, underlined by the
        // application — the standard Android behaviour, and the reason the user
        // can see where the text will land.
        val connection = currentInputConnection
        if (connection == null) {
            // Worth knowing about: without a connection the keyboard looks alive
            // and types into nothing.
            report("no input connection; composition cannot be shown")
            return
        }
        // The letters stay in the field, underlined by the application, whether
        // or not the candidate list is open: the point of showing them is that
        // the user can see where the text will land. Only the candidate page
        // depends on the list being open.
        connection.setComposingText(if (composing.isEmpty()) "" else sentence, 1)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Set here as well as in onCreate, because the framework re-applies the
        // window's layout when it shows it — so a size set once at startup is
        // gone by the time the keyboard first appears. The symptom is a keyboard
        // that works the first time and not the second, which is worse than one
        // that never works.
        window?.window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
        )
    }

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        engine?.reset()
        // Passwords and numbers get the system keyboard: an input method that
        // covers a numeric field with a Bopomofo board is one the user fights.
        englishMode = info?.inputType?.let {
            val type = it and InputType.TYPE_MASK_CLASS
            type == InputType.TYPE_CLASS_NUMBER ||
                type == InputType.TYPE_CLASS_PHONE ||
                (it and InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0
        } ?: false
        refresh()
    }

    override fun onFinishInput() {
        // Leaving a field ends the sentence: a half-typed reading carried into
        // the next app would be typed into it.
        engine?.reset()
        super.onFinishInput()
    }

    override fun onDestroy() {
        engine?.let { engine ->
            // Saved on the worker: a dictionary write on the main thread during
            // teardown is a dropped frame at exactly the wrong moment.
            val path = userDictionary().absolutePath
            worker.execute {
                engine.saveUserDictionary(path)
                engine.close()
            }
        }
        engine = null
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PingZhu"

        const val KEY_SCRIPT = "output_script"
        const val KEY_LAYOUT = "layout"

        /**
         * The Latin board, for numeric and password fields.
         *
         * A Bopomofo board over a phone-number field is something the user has to
         * fight, and Android has no way to ask for "the system keyboard" — so an
         * input method that handles other people's fields has to bring its own.
         */
        private val QWERTY_ROWS: List<List<KeyboardView.Key>> = listOf(
            "1234567890".map { KeyboardView.Key(it, it.toString()) },
            "qwertyuiop".map { KeyboardView.Key(it, it.toString()) },
            "asdfghjkl".map { KeyboardView.Key(it, it.toString()) },
            "zxcvbnm".map { KeyboardView.Key(it, it.toString()) } + listOf(
                KeyboardView.Key(' ', "空白", weight = 3f, function = KeyboardView.Key.Function.Space),
                KeyboardView.Key('\b', "⌫", function = KeyboardView.Key.Function.Backspace),
                KeyboardView.Key('\n', "↵", function = KeyboardView.Key.Function.Enter),
            ),
        )
    }
}

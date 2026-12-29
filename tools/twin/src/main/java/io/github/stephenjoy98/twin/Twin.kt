package io.github.stephenjoy98.twin

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.widget.TextView
import io.github.stephenjoy98.medicrx.sharing.SharedSetting
import io.github.stephenjoy98.medicrx.sharing.SharedSettings
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The other app of the smoke test. It takes any value, so it can also hand out one that MedicRx doesn't know. */
class TwinApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SharedSettings.init(getSharedPreferences("twin", MODE_PRIVATE), SharedSetting("date_format", { true }, {}))
    }
}

/** Shows the date format it has. `--es set <pattern>` chooses one, `--ez same <true or false>` turns the switch. */
class TwinActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = TextView(this).apply { textSize = 24f; setPadding(60, 300, 60, 60) }
        setContentView(text)
        scope.launch {
            if (intent.hasExtra("same")) SharedSettings.setOn(this@TwinActivity, intent.getBooleanExtra("same", true))
            SharedSettings.pull(this@TwinActivity)
            intent.getStringExtra("set")?.let { SharedSettings.choose("date_format", it) }
            text.text = "Twin has ${SharedSettings.choice("date_format")?.value ?: "nothing chosen"}\n" +
                SharedSettings.summary("Twin", SharedSettings.on.value, SharedSettings.neighbours.value)
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}

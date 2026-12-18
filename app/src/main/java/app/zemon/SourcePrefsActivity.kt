package app.zemon

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.preference.DialogPreference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.forEach
import app.zemon.ext.ExtensionManager
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.preferenceKey
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Shows an extension's own settings (ConfigurableAnimeSource.setupPreferenceScreen) the same way
 * Aniyomi does: a PreferenceFragmentCompat whose screen is filled in by the extension.
 */
class SourcePrefsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(EXTRA_SOURCE, -1L)
        val source = Injekt.get<ExtensionManager>().findSource(id)
        if (source !is ConfigurableAnimeSource) {
            finish()
            return
        }
        title = (source as AnimeSource).name
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { v, insets ->
            v.updatePadding(bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom)
            insets
        }
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(android.R.id.content, PrefsFragment().apply { arguments = Bundle().apply { putLong(EXTRA_SOURCE, id) } })
                .commit()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    class PrefsFragment : PreferenceFragmentCompat() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            val id = requireArguments().getLong(EXTRA_SOURCE)
            val source = Injekt.get<ExtensionManager>().findSource(id) as? ConfigurableAnimeSource ?: return
            preferenceManager.sharedPreferencesName = source.preferenceKey()
            preferenceManager.sharedPreferencesMode = Context.MODE_PRIVATE
            val screen = preferenceManager.createPreferenceScreen(requireContext())
            source.setupPreferenceScreen(screen)
            screen.forEach { pref ->
                pref.isIconSpaceReserved = false
                if (pref is DialogPreference) pref.dialogTitle = pref.title
            }
            preferenceScreen = screen
        }
    }

    companion object {
        const val EXTRA_SOURCE = "sourceId"

        fun isConfigurable(source: AnimeSource?) = source is ConfigurableAnimeSource

        fun open(ctx: Context, sourceId: Long) {
            ctx.startActivity(Intent(ctx, SourcePrefsActivity::class.java).putExtra(EXTRA_SOURCE, sourceId))
        }
    }
}

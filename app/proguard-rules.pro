-dontobfuscate
# Settings screens are only referenced from preferences XML
-keep class fr.neamar.kiss.settings.** extends androidx.preference.PreferenceFragmentCompat
-optimizations !code/allocation/variable

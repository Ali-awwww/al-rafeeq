package com.aistudio.rafeeq.app.quiz

import com.aistudio.rafeeq.app.BuildConfig
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.SupabaseClient
import kotlinx.serialization.json.Json

/**
 * Supabase client for the quiz ONLY (rule L1: no fake cloud config).
 *
 * The project is the old Sibaq project (jobugefmtkuoboyfhmjq) with clean
 * data at launch (Q1-ii). The anon key is a credential: it comes from
 * local.properties / CI secrets via BuildConfig — never hardcoded, never
 * logged. If it is absent, the client is NOT built and the quiz section
 * shows an honest "المسابقة غير مفعّلة بعد" state instead of a lying
 * "connected".
 */
sealed interface SupabaseState {
    data class Ready(val client: SupabaseClient) : SupabaseState
    /** Missing configuration — show the honest disabled state. */
    data object NotConfigured : SupabaseState
}

object SupabaseClientProvider {

    /** Public project endpoint (not a secret); the key is the secret. */
    const val DEFAULT_URL = "https://jobugefmtkuoboyfhmjq.supabase.co"

    fun state(): SupabaseState {
        val url = BuildConfig.SUPABASE_URL.ifBlank { DEFAULT_URL }
        val key = BuildConfig.SUPABASE_ANON_KEY
        if (key.isBlank()) return SupabaseState.NotConfigured
        val client = createSupabaseClient(supabaseUrl = url, supabaseKey = key) {
            // Explicit lenient serializer (F15c): unknown columns (e.g. the
            // legacy current_question_index) must NEVER break decoding,
            // and neither must a questions.id that arrives as a number
            // instead of a string — isLenient tolerates the latter at the
            // JSON level; the id TYPE itself is a LAUNCH step-2 check.
            defaultSerializer = KotlinXSerializer(Json { ignoreUnknownKeys = true; isLenient = true })
            install(Auth) {
                scheme = "com.aistudio.rafeeq.app"
                host = "auth-callback"
            }
            install(Postgrest)
            install(Realtime)
        }
        return SupabaseState.Ready(client)
    }

    fun isConfigured(): Boolean = BuildConfig.SUPABASE_ANON_KEY.isNotBlank()
}

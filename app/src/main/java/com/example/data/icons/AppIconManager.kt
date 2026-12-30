package com.example.data.icons

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.example.R
import java.util.Calendar
import java.util.Locale

const val APP_ICON_MODE_AUTO = "auto"
const val MAX_SPECIAL_GREETINGS_PER_DAY = 3

data class SpecialDayGreeting(
    val option: AppIconOption,
    val title: String,
    val message: String,
    val badge: String
)

enum class AppIconOption(
    val id: String,
    val aliasName: String,
    val label: String,
    val dateLabel: String,
    val dates: List<Pair<Int, Int>>,
    val greetingTitle: String?,
    val greetingMessage: String?,
    @param:DrawableRes val previewRes: Int
) {
    DEFAULT(
        id = "default",
        aliasName = ".LauncherDefault",
        label = "Padrão",
        dateLabel = "Dia a dia",
        dates = emptyList(),
        greetingTitle = null,
        greetingMessage = null,
        previewRes = R.drawable.ic_manga_reader_icon
    ),
    DAILY_READING(
        id = "daily_reading",
        aliasName = ".LauncherDailyReading",
        label = "Lendo na poltrona",
        dateLabel = "Dia a dia",
        dates = emptyList(),
        greetingTitle = null,
        greetingMessage = null,
        previewRes = R.drawable.img_icon_daily_reading
    ),
    DAILY_BED(
        id = "daily_bed",
        aliasName = ".LauncherDailyBed",
        label = "Juntos na cama",
        dateLabel = "Dia a dia",
        dates = emptyList(),
        greetingTitle = null,
        greetingMessage = null,
        previewRes = R.drawable.img_icon_daily_bed
    ),
    DAILY_CAPYBARA(
        id = "daily_capybara",
        aliasName = ".LauncherDailyCapybara",
        label = "Capivara leitora",
        dateLabel = "Dom · 7/14/21/28",
        dates = emptyList(),
        greetingTitle = null,
        greetingMessage = null,
        previewRes = R.drawable.img_icon_daily_capybara
    ),
    NEW_YEAR(
        id = "new_year",
        aliasName = ".LauncherNewYear",
        label = "Ano Novo",
        dateLabel = "31/12–01/01",
        dates = listOf(12 to 31, 1 to 1),
        greetingTitle = "Feliz Ano Novo!",
        greetingMessage = "Que o novo ano traga saúde, paz, realizações e muitos momentos especiais para Rafael e Patricia! 🥂✨",
        previewRes = R.drawable.img_icon_new_year
    ),
    CARNIVAL(
        id = "carnival",
        aliasName = ".LauncherCarnival",
        label = "Carnaval",
        dateLabel = "Data móvel",
        dates = emptyList(),
        greetingTitle = "Bom Carnaval!",
        greetingMessage = "Que não falte alegria, risadas e tempo gostoso para Rafael e Patricia curtirem ou descansarem juntos! 🎭🎉",
        previewRes = R.drawable.img_icon_carnival
    ),
    RPG_DAY(
        id = "rpg_day",
        aliasName = ".LauncherRpgDay",
        label = "Dia do RPG",
        dateLabel = "24/02 · 27/07",
        dates = listOf(2 to 24, 7 to 27),
        greetingTitle = "Hoje é Dia do RPG!",
        greetingMessage = "Que nunca faltem boas histórias, mesas divertidas e aquele 20 natural na hora certa! Um ótimo dia para Rafael e Patricia! 🎲⚔️",
        previewRes = R.drawable.img_icon_rpg_day
    ),
    GM_DAY(
        id = "gm_day",
        aliasName = ".LauncherGmDay",
        label = "Dia do Mestre",
        dateLabel = "04/03",
        dates = listOf(3 to 4),
        greetingTitle = "Hoje é Dia do Mestre de RPG!",
        greetingMessage = "Para quem cria mundos, prepara encontros e conduz aventuras inesquecíveis: feliz Dia do Mestre, Rafael! Boas sessões e ótimas histórias! 🐉🎲",
        previewRes = R.drawable.img_icon_gm_day
    ),
    WOMENS_DAY(
        id = "womens_day",
        aliasName = ".LauncherWomensDay",
        label = "Dia da Mulher",
        dateLabel = "08/03",
        dates = listOf(3 to 8),
        greetingTitle = "Feliz Dia da Mulher, Patricia!",
        greetingMessage = "Um dia especial para celebrar a força, a luz e o sorriso incrível da Patricia! 💐✨",
        previewRes = R.drawable.img_icon_womens_day
    ),
    EASTER(
        id = "easter",
        aliasName = ".LauncherEaster",
        label = "Páscoa",
        dateLabel = "Data móvel",
        dates = emptyList(),
        greetingTitle = "Feliz Páscoa!",
        greetingMessage = "Que este domingo seja doce, tranquilo e cheio de carinho (e muito chocolate) para Rafael e Patricia! 🐰🍫",
        previewRes = R.drawable.img_icon_easter
    ),
    BOOK_DAY(
        id = "book_day",
        aliasName = ".LauncherBookDay",
        label = "Dia do Livro",
        dateLabel = "23/04",
        dates = listOf(4 to 23),
        greetingTitle = "Feliz Dia do Livro!",
        greetingMessage = "Que nunca faltem boas histórias, mangás marcantes e tempo gostoso para ler juntos! 📚✨",
        previewRes = R.drawable.img_icon_book_day
    ),
    STAR_WARS(
        id = "star_wars",
        aliasName = ".LauncherStarWars",
        label = "Star Wars Day",
        dateLabel = "04/05",
        dates = listOf(5 to 4),
        greetingTitle = "Que a Força esteja com vocês!",
        greetingMessage = "May the 4th be with you, Rafael e Patricia! Um dia épico digno de uma galáxia muito, muito distante! ⚔️🌌",
        previewRes = R.drawable.img_icon_star_wars
    ),
    NERD_DAY(
        id = "nerd_day",
        aliasName = ".LauncherNerdDay",
        label = "Orgulho Nerd",
        dateLabel = "25/05",
        dates = listOf(5 to 25),
        greetingTitle = "Feliz Dia do Orgulho Nerd!",
        greetingMessage = "Não entrem em pânico — e não esqueçam a toalha! Bom proveito com mangás, jogos e café, Rafael e Patricia! 🚀🎮",
        previewRes = R.drawable.img_icon_nerd_day
    ),
    FIRST_CHAT(
        id = "first_chat",
        aliasName = ".LauncherFirstChat",
        label = "Primeiro papo",
        dateLabel = "10/06",
        dates = listOf(6 to 10),
        greetingTitle = "Dia do primeiro papo!",
        greetingMessage = "Tudo começou com uma conversa simples pelo celular e virou a melhor história de Rafael e Patricia. 💕",
        previewRes = R.drawable.img_icon_first_chat
    ),
    VALENTINES(
        id = "valentines",
        aliasName = ".LauncherValentines",
        label = "Dia dos Namorados",
        dateLabel = "12/06",
        dates = listOf(6 to 12),
        greetingTitle = "Feliz Dia dos Namorados, Rafael e Patricia!",
        greetingMessage = "Que o carinho, o riso e a parceria de vocês continuem crescendo a cada capítulo juntos. ❤️",
        previewRes = R.drawable.img_icon_valentines
    ),
    WEDDING(
        id = "wedding",
        aliasName = ".LauncherWedding",
        label = "Casamento",
        dateLabel = "19/06",
        dates = listOf(6 to 19),
        greetingTitle = "Feliz aniversário de casamento, Rafael e Patricia!",
        greetingMessage = "Celebrando mais um ano de amor, companheirismo e cumplicidade de vocês dois! 💍✨",
        previewRes = R.drawable.img_icon_wedding
    ),
    WINTER(
        id = "winter",
        aliasName = ".LauncherWinter",
        label = "Início do Inverno",
        dateLabel = "21/06",
        dates = listOf(6 to 21),
        greetingTitle = "Chegou o inverno!",
        greetingMessage = "Combinação perfeita para Rafael e Patricia: cobertor quentinho, bebida quente e maratona de mangá! ☕❄️",
        previewRes = R.drawable.img_icon_winter
    ),
    FESTA_JUNINA(
        id = "festa_junina",
        aliasName = ".LauncherFestaJunina",
        label = "Festa Junina",
        dateLabel = "24/06",
        dates = listOf(6 to 24),
        greetingTitle = "Viva São João!",
        greetingMessage = "Olha a fogueira! Que não falte quentão, paçoca e boa companhia para Rafael e Patricia! 🔥🎉",
        previewRes = R.drawable.img_icon_festa_junina
    ),
    WIFE_BIRTHDAY(
        id = "wife_birthday",
        aliasName = ".LauncherWifeBirthday",
        label = "Aniversário dela",
        dateLabel = "05/07",
        dates = listOf(7 to 5),
        greetingTitle = "Hoje é aniversário de Patricia!",
        greetingMessage = "Muitas felicidades, muita alegria e tudo de mais lindo para Patricia! Que seu dia seja iluminado, leve e cheio de sorrisos. Parabéns! 🎂✨",
        previewRes = R.drawable.img_icon_wife_birthday
    ),
    FRIENDS_DAY(
        id = "friends_day",
        aliasName = ".LauncherFriendsDay",
        label = "Dia do Amigo",
        dateLabel = "20/07",
        dates = listOf(7 to 20),
        greetingTitle = "Feliz Dia do Amigo!",
        greetingMessage = "Celebrando as melhores amizades — principalmente a parceria diária de Rafael e Patricia! ✌️💛",
        previewRes = R.drawable.img_icon_friends_day
    ),
    HUSBAND_BIRTHDAY(
        id = "husband_birthday",
        aliasName = ".LauncherHusbandBirthday",
        label = "Seu aniversário",
        dateLabel = "27/08",
        dates = listOf(8 to 27),
        greetingTitle = "Hoje é aniversário de Rafael!",
        greetingMessage = "Muitas felicidades, muita alegria, saúde e conquistas para Rafael! Que este novo ciclo traga ótimas aventuras e leituras. Parabéns! 🎂🎉",
        previewRes = R.drawable.img_icon_husband_birthday
    ),
    HALLOWEEN(
        id = "halloween",
        aliasName = ".LauncherHalloween",
        label = "Halloween",
        dateLabel = "31/10",
        dates = listOf(10 to 31),
        greetingTitle = "Doces ou travessuras?",
        greetingMessage = "Noite perfeita para uns mangás de mistério (ou só uns doces mesmo), Rafael e Patricia! Feliz Halloween! 🎃🦇",
        previewRes = R.drawable.img_icon_halloween
    ),
    CHRISTMAS(
        id = "christmas",
        aliasName = ".LauncherChristmas",
        label = "Natal",
        dateLabel = "24/12–25/12",
        dates = listOf(12 to 24, 12 to 25),
        greetingTitle = "Feliz Natal, Rafael e Patricia!",
        greetingMessage = "Que o Natal de vocês seja quentinho, cheio de paz, gratidão e bons momentos em família! 🎄✨",
        previewRes = R.drawable.img_icon_christmas
    );

    val isSpecialDay: Boolean get() = greetingTitle != null && greetingMessage != null

    companion object {
        val dailyRotationOptions: List<AppIconOption> = listOf(DEFAULT, DAILY_READING, DAILY_BED)
        val dailyOptions: List<AppIconOption> = listOf(DEFAULT, DAILY_READING, DAILY_BED, DAILY_CAPYBARA)
        val specialOptions: List<AppIconOption> = entries.filter { it.isSpecialDay }

        val validModes: Set<String> = buildSet {
            add(APP_ICON_MODE_AUTO)
            entries.forEach { add(it.id) }
        }

        fun fromId(id: String?): AppIconOption? = entries.firstOrNull { it.id == id }

        /** Calculates Gregorian Easter Sunday (month 1..12, day 1..31) using Meeus/Jones/Butcher. */
        fun easterSunday(year: Int): Pair<Int, Int> {
            val a = year % 19
            val b = year / 100
            val c = year % 100
            val d = b / 4
            val e = b % 4
            val f = (b + 8) / 25
            val g = (b - f + 1) / 3
            val h = (19 * a + b - d - g + 15) % 30
            val i = c / 4
            val k = c % 4
            val l = (32 + 2 * e + 2 * i - h - k) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val month = (h + l - 7 * m + 114) / 31
            val day = ((h + l - 7 * m + 114) % 31) + 1
            return month to day
        }

        private fun offsetFromEaster(year: Int, daysDelta: Int): Pair<Int, Int> {
            val (easterMonth, easterDay) = easterSunday(year)
            val cal = Calendar.getInstance().apply {
                clear()
                set(year, easterMonth - 1, easterDay)
                add(Calendar.DAY_OF_MONTH, daysDelta)
            }
            return (cal.get(Calendar.MONTH) + 1) to cal.get(Calendar.DAY_OF_MONTH)
        }

        /** Returns the special icon matching the full [calendar] date, including movable holidays. */
        fun forCalendar(calendar: Calendar): AppIconOption {
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH) + 1
            val day = calendar.get(Calendar.DAY_OF_MONTH)
            val today = month to day

            // Fixed dates take precedence so personal milestones are never shadowed.
            entries.firstOrNull { today in it.dates }?.let { return it }

            // Movable holidays calculated dynamically for any year.
            if (today == easterSunday(year)) return EASTER
            val carnivalDays = (-50..-47).map { offsetFromEaster(year, it) }.toSet()
            if (today in carnivalDays) return CARNIVAL

            return DEFAULT
        }

        /** Returns the special icon matching a fixed [month] (1..12) and [day] (1..31), or [DEFAULT]. */
        fun forDate(month: Int, day: Int): AppIconOption =
            entries.firstOrNull { (month to day) in it.dates } ?: DEFAULT

        /** Surprise rule for the cute capybara: non-holiday Sundays and days 7, 14, 21, and 28. */
        fun isCapybaraSurpriseDay(calendar: Calendar): Boolean =
            calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY ||
                calendar.get(Calendar.DAY_OF_MONTH) % 7 == 0

        /** Advances the everyday icon rotation index cleanly within [dailyRotationOptions]. */
        fun nextDailyRotationIndex(currentIndex: Int): Int =
            (currentIndex + 1).mod(dailyRotationOptions.size)

        /** Resolves which launcher icon should be active for the given [mode], [calendar], and [dailyRotationIndex]. */
        fun resolveForMode(
            mode: String?,
            calendar: Calendar = Calendar.getInstance(),
            dailyRotationIndex: Int = 0
        ): AppIconOption {
            if (mode.isNullOrBlank() || mode == APP_ICON_MODE_AUTO) {
                val special = forCalendar(calendar)
                if (special != DEFAULT) return special
                if (isCapybaraSurpriseDay(calendar)) return DAILY_CAPYBARA
                return dailyRotationOptions[dailyRotationIndex.mod(dailyRotationOptions.size)]
            }
            return fromId(mode) ?: DEFAULT
        }

        /** Stable yyyy-MM-dd key used to show each special greeting only once per day. */
        fun dateKey(calendar: Calendar = Calendar.getInstance()): String = String.format(
            Locale.ROOT,
            "%04d-%02d-%02d",
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH)
        )

        /** Key combining the calendar day and icon id so switching test icons gets its own 3-open counter. */
        fun greetingKey(option: AppIconOption, calendar: Calendar = Calendar.getInstance()): String =
            "${dateKey(calendar)}|${option.id}"

        /** Returns true when the special greeting for [currentKey] has been shown fewer than [maxPerDay] times. */
        fun shouldShowGreeting(
            storedKey: String?,
            storedCount: Int,
            currentKey: String,
            maxPerDay: Int = MAX_SPECIAL_GREETINGS_PER_DAY
        ): Boolean = if (storedKey != currentKey) true else storedCount < maxPerDay

        /** Next persisted count after displaying [currentKey]. */
        fun nextGreetingCount(storedKey: String?, storedCount: Int, currentKey: String): Int =
            if (storedKey != currentKey) 1 else storedCount + 1

        /** Builds the celebratory opening greeting for [option], tailoring copy for multi-day dates. */
        fun greetingFor(option: AppIconOption, calendar: Calendar = Calendar.getInstance()): SpecialDayGreeting? {
            val baseTitle = option.greetingTitle ?: return null
            val baseMessage = option.greetingMessage ?: return null
            val month = calendar.get(Calendar.MONTH) + 1
            val day = calendar.get(Calendar.DAY_OF_MONTH)

            val tailoredMessage = when {
                option == NEW_YEAR && month == 12 && day == 31 ->
                    "Que a virada traga saúde, paz, boas risadas e muitos momentos lindos para Rafael e Patricia! 🥂✨"
                option == RPG_DAY && month == 7 && day == 27 ->
                    "Hoje é Gygax Day — Dia do RPG! Homenagem ao criador do D&D e a todo mundo que ama viver grandes aventuras. Que os dados rolem 20 natural! 🎲⚔️"
                else -> baseMessage
            }
            val badge = when {
                option == NEW_YEAR && ((month == 12 && day == 31) || (month == 1 && day == 1)) ->
                    String.format(Locale.ROOT, "%02d/%02d", day, month)
                option == CHRISTMAS && month == 12 && (day == 24 || day == 25) ->
                    String.format(Locale.ROOT, "%02d/%02d", day, month)
                option == RPG_DAY && ((month == 2 && day == 24) || (month == 7 && day == 27)) ->
                    String.format(Locale.ROOT, "%02d/%02d", day, month)
                else -> option.dateLabel
            }
            return SpecialDayGreeting(
                option = option,
                title = baseTitle,
                message = tailoredMessage,
                badge = badge
            )
        }
    }
}

object AppIconManager {
    /** Manifest namespace where activity-alias names are declared (distinct from applicationId). */
    const val ALIAS_NAMESPACE = "com.example"

    fun aliasClassName(option: AppIconOption): String =
        "$ALIAS_NAMESPACE${option.aliasName}"

    fun componentName(packageName: String, option: AppIconOption): ComponentName =
        ComponentName(packageName, aliasClassName(option))

    @Volatile
    private var suppressSyncUntilElapsedMs: Long = 0L

    /**
     * Suppresses automatic icon sync during the next onStop() (e.g. when opening
     * system file pickers, permission dialogs, or the CAPTCHA verification WebView),
     * preventing Android from killing the process while waiting for the result.
     */
    fun suppressNextSync(windowMs: Long = 60_000L) {
        suppressSyncUntilElapsedMs = System.nanoTime() / 1_000_000L + windowMs
    }

    /** Returns true (and clears the flag) if an automatic sync was suppressed. */
    fun consumeSuppressedSync(): Boolean {
        val until = suppressSyncUntilElapsedMs
        if (until == 0L) return false
        suppressSyncUntilElapsedMs = 0L
        return (System.nanoTime() / 1_000_000L) <= until
    }

    /**
     * Switches the active launcher activity-alias to [target].
     * Enables the new alias before disabling the previous ones to prevent launcher hiccups.
     * Returns true if a change was applied.
     */
    fun applyIcon(context: Context, target: AppIconOption): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        val targetComponent = componentName(pkg, target)

        val currentTargetState = pm.getComponentEnabledSetting(targetComponent)
        val targetAlreadyActive = currentTargetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (target == AppIconOption.DEFAULT && currentTargetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        val anyOtherActive = AppIconOption.entries.any { option ->
            if (option == target) return@any false
            val state = pm.getComponentEnabledSetting(componentName(pkg, option))
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (option == AppIconOption.DEFAULT && state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        }

        if (targetAlreadyActive && !anyOtherActive) return false

        // Enable target first so the launcher always sees an active MAIN/LAUNCHER component.
        pm.setComponentEnabledSetting(
            targetComponent,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )

        AppIconOption.entries.forEach { option ->
            if (option != target) {
                pm.setComponentEnabledSetting(
                    componentName(pkg, option),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
        return true
    }

    fun syncForMode(
        context: Context,
        mode: String?,
        calendar: Calendar = Calendar.getInstance(),
        dailyRotationIndex: Int = 0
    ): Boolean {
        val target = AppIconOption.resolveForMode(mode, calendar, dailyRotationIndex)
        return runCatching { applyIcon(context, target) }
            .onFailure { android.util.Log.e("AppIconManager", "Falha ao sincronizar ícone ${target.id}", it) }
            .getOrDefault(false)
    }
}

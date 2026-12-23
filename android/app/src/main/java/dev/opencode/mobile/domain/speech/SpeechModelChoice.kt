package dev.opencode.mobile.domain.speech

/**
 * Which speech model dictation uses, as one immutable value with the rules for changing it.
 *
 * - [chosen]: the model on the dictation card, the one Download fetches. Only the chosen model
 *   can be unfinished, so nothing downloads out of sight.
 * - [picked]: the person asked for [chosen]; otherwise the app keeps it on its automatic pick.
 * - [active]: the installed model that knows [spoken] and dictation uses now; null means
 *   dictation needs a download first.
 *
 * Every change returns a [settled] value. Nothing here deletes a file: the owner compares the
 * value before and after (see [droppedCustomModels]).
 */
data class SpeechModelChoice(
    /** Picker order: the catalogue, found models, then built-in dictation when the phone has it. */
    val models: List<SpeechModel>,
    val spoken: String,
    val phases: Map<String, SpeechModelPhase> = emptyMap(),
    val chosen: String? = null,
    val picked: Boolean = false,
    val active: String? = null,
) {
    fun model(id: String?): SpeechModel? = id?.let { wanted -> models.firstOrNull { it.id == wanted } }

    fun phaseOf(id: String?): SpeechModelPhase = id?.let(phases::get) ?: SpeechModelPhase.None

    fun installed(id: String?): Boolean = phaseOf(id) == SpeechModelPhase.Installed

    /** Downloaded models, without built-in dictation. */
    val onPhone: List<SpeechModel> get() = models.filter { installed(it.id) && !it.builtIn }

    fun fits(id: String?): Boolean = model(id)?.knows(spoken) == true

    fun usable(id: String?): Boolean = fits(id) && installed(id)

    /** The chosen model is downloading or waiting for Wi-Fi. */
    val busy: Boolean get() = phaseOf(chosen).isBusy

    /** Dictation can start now. */
    val ready: Boolean get() = active != null

    /**
     * The default for the language: English → Parakeet V2; another European language → Parakeet Ultra; else
     * Whisper Small. None when that model doesn't know the language, which only a removed found model's language
     * can lead to: the card is the gap.
     */
    fun suggested(): SpeechModel? =
        when {
            spoken == "en" -> model(SpeechModelCatalogue.PARAKEET_V2)
            spoken in SpeechModelCatalogue.EUROPEAN -> model(SpeechModelCatalogue.PARAKEET_ULTRA)
            else -> model(SpeechModelCatalogue.WHISPER_SMALL)
        }?.takeIf { it.knows(spoken) }

    /** Without a choice: a usable suggestion, the usable active model, a model on the phone that fits, else the suggestion. */
    fun automatic(): String? {
        val best = suggested()
        if (best != null && usable(best.id)) return best.id
        if (usable(active)) return active
        return (onPhone.firstOrNull { fits(it.id) } ?: best)?.id
    }

    /** Puts [id] on the card. An unfinished model it replaces loses its progress, and a found one leaves the picker. */
    fun withChosen(id: String?): SpeechModelChoice {
        val old = chosen
        val next = copy(chosen = id)
        val oldModel = model(old)
        if (old == id || oldModel == null || installed(old)) return next
        return next.copy(
            phases = phases - oldModel.id,
            models = if (oldModel.custom) models.filter { it.id != oldModel.id } else models,
        )
    }

    fun settled(): SpeechModelChoice {
        var s = this
        if (!s.fits(s.chosen) || !s.picked && !s.installed(s.chosen)) s = s.copy(picked = false).withChosen(s.automatic())
        if (s.usable(s.chosen)) s = s.copy(active = s.chosen)
        if (!s.usable(s.active)) s = s.copy(active = s.onPhone.firstOrNull { s.fits(it.id) }?.id)
        return s
    }

    fun pick(id: String): SpeechModelChoice = if (model(id) == null) this else copy(picked = true).withChosen(id).settled()

    /** Changing language re-evaluates the chosen model; it never deletes anything. */
    fun speak(code: String): SpeechModelChoice = if (code == spoken) this else copy(spoken = code).settled()

    /** Starts the chosen model's download; nothing when it is busy, installed or missing. */
    fun startDownload(): SpeechModelChoice {
        val model = model(chosen) ?: return this
        if (busy || installed(model.id) || model.builtIn) return this
        val done = (phaseOf(model.id) as? SpeechModelPhase.WaitingForWifi)?.done ?: 0L
        return copy(picked = true, phases = phases + (model.id to SpeechModelPhase.Downloading(done, model.bytes))).settled()
    }

    /** Stops the chosen model's download; it shows Download again. */
    fun cancel(): SpeechModelChoice = if (installed(chosen) || chosen == null) this else copy(phases = phases - chosen).settled()

    fun withPhase(
        id: String,
        phase: SpeechModelPhase,
    ): SpeechModelChoice = if (model(id) == null) this else copy(phases = phases + (id to phase)).settled()

    /** Where dictation goes when [id] is removed: another model on the phone that fits, or none. */
    fun nextAfterRemoving(id: String): SpeechModel? = onPhone.firstOrNull { it.id != id && fits(it.id) }

    fun removed(id: String): SpeechModelChoice {
        val model = model(id) ?: return this
        val next = nextAfterRemoving(id)
        return copy(
            picked = if (id == chosen) false else picked,
            active = if (id == active) next?.id else active,
            phases = phases - id,
            models = if (model.custom) models.filter { it.id != id } else models,
        ).settled()
    }

    /** Adds a found model before built-in dictation, unless it is listed already. */
    fun adding(model: SpeechModel): SpeechModelChoice {
        if (model(model.id) != null) return this
        val builtIn = models.indexOfFirst { it.builtIn }
        val list = models.toMutableList().apply { if (builtIn >= 0) add(builtIn, model) else add(model) }
        return copy(models = list)
    }

    /** Found models this value had and [next] no longer lists: the owner forgets them. */
    fun droppedCustomModels(next: SpeechModelChoice): List<SpeechModel> = models.filter { it.custom && next.model(it.id) == null }
}

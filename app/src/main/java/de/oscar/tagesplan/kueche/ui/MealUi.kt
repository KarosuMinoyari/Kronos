/*
 * Zustand der Essens-Eingabe (ViewModel).
 */
package de.oscar.tagesplan.kueche.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.kueche.logik.Dish
import de.oscar.tagesplan.kueche.logik.InputKind
import de.oscar.tagesplan.kueche.logik.MealCosts.formatCents
import de.oscar.tagesplan.kueche.logik.MealInput
import de.oscar.tagesplan.kueche.logik.Snack

/** So lange bleibt eine offene Eingabe nach dem Zurückkehren (Entsperren, Galerie, Kamera) erhalten. */
private const val INPUT_KEEP_MS = 10 * 60 * 1000L

/**
 * Essens-Check für Heute und Sperrbildschirm-Karte: offene Eingabe und Änderungszähler. Ein ViewModel mit gespeichertem
 * Zustand: Kalorien, Preis und Auswahl überstehen Entsperren, Galerie, Kamera und Neuaufbau der Activity (seit 1.42.0).
 * [onChanged] nach jedem Speichern.
 *
 * @property saved gespeicherter Wert
 */
class MealUi(private val saved: SavedStateHandle = SavedStateHandle()) : ViewModel() {
    var onChanged: () -> Unit = {}
    /** Offene Eingabe; im SavedStateHandle, damit sie einen Neuaufbau der Activity übersteht */
    var input by mutableStateOf(MealInput.decode(saved.get<String>("input")))
        private set
    var version by mutableIntStateOf(0)
    /** true = die Kamera für das Frühstücksfoto ist offen (nicht gesichert: nach einem Neuaufbau ist sie zu) */
    var photo by mutableStateOf(false)
        private set
    private var touched = saved.get<Long>("touched") ?: 0L

    val open: Meal? get() = input.meal.takeIf { input.kind == InputKind.Meal }
    val away get() = input.away

    /**
     * Ändert die Eingabe und sichert sie.
     *
     * @param change liefert aus der alten die neue Eingabe
     */
    fun update(change: (MealInput) -> MealInput) {
        input = change(input)
        touched = System.currentTimeMillis()
        saved["input"] = input.encode()
        saved["touched"] = touched
    }

    /**
     * Öffnet die Eingabe einer Mahlzeit.
     *
     * @param meal Mahlzeit
     * @param away true = auswärts gegessen
     * @param dish Rezept
     */
    fun openMeal(meal: Meal, away: Boolean, dish: Dish?) =
        update { MealInput(InputKind.Meal, meal, away, target = "Price", dishId = dish?.id, amounts = dish?.ingredients.orEmpty()) }

    /**
     * [editing] = vorhandenen Snack ändern (Werte vorausgefüllt).
     *
     * @param editing Snack, der geändert wird, null = neuer
     */
    fun openSnack(editing: Snack? = null) = update {
        MealInput(
            InputKind.Snack, snackId = editing?.id,
            typed = editing?.let { mapOf("Kcal" to it.kcal.toString(), "Price" to formatCents(it.cents)) }.orEmpty(),
        )
    }

    /** Schließt die Eingabe. */
    fun close() = update { MealInput() }

    /** Öffnet die Kamera für das Frühstücksfoto. */
    fun openPhoto() { photo = true }

    /** Schließt die Kamera für das Frühstücksfoto. */
    fun closePhoto() { photo = false }

    /** Meldet eine Änderung an Mahlzeiten. */
    fun changed() {
        version++
        onChanged()
    }

    /**
     * Eine liegengebliebene Eingabe (länger als [INPUT_KEEP_MS] nicht berührt) verwerfen.
     *
     * @param now aktueller Zeitpunkt
     */
    fun dropStale(now: Long = System.currentTimeMillis()) {
        if (input.active && now - touched > INPUT_KEEP_MS) close()
    }
}

/**
 * Holt den Zustand der Essens-Eingabe.
 *
 * @param activity zugehörige Activity
 * @return ViewModel der Activity
 */
fun mealUiOf(activity: ComponentActivity): MealUi = ViewModelProvider(activity)[MealUi::class.java]

/**
 * Sucht die Activity zu einem Context.
 *
 * @return Activity oder null
 */
internal tailrec fun android.content.Context.componentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is android.content.ContextWrapper -> baseContext.componentActivity()
    else -> null
}

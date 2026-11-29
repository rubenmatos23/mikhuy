package com.crazyapps.mikhuy.model

/** Cooking-mode content of one dish: what to have ready, then one screen per step. */
data class DishSteps(
    val dishId: DishId,
    val tools: List<String>,
    /** Finish screen line, e.g. "Serve it in a bowl, add the toppings, and take a photo to get your score." */
    val serve: String,
    val steps: List<Step>,
)

data class Step(
    val text: String,
    /** Ids of the dish's [Ingredient]s this step uses, shown in "For this step". */
    val ingredientIds: List<String> = emptyList(),
    /** Optional "Chef's tip". */
    val tip: String? = null,
    /** Link to the step photo, like [Dish.image]. Null until media exists. */
    val image: String? = null,
    /** Link to a short looping clip (later). */
    val video: String? = null,
)

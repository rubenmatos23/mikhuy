package com.crazyapps.mikhuy.data

import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.Difficulty
import com.crazyapps.mikhuy.model.Difficulty.Easy
import com.crazyapps.mikhuy.model.Difficulty.Hard
import com.crazyapps.mikhuy.model.Difficulty.Medium
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.Ingredient

/**
 * Local sample content until the backend exists (recipes live in the backend, see docs/mvp-spec.md).
 * Texts are sample content, not tested recipes.
 */
object SampleContent {

    val countries: List<Country> = listOf(
        country("PER", "Peru") {
            dish("per-ceviche", "Ceviche", Medium, 40, 4,
                about = "Raw white fish cured in fresh lime juice with red onion, chili and coriander. It is served cold with sweet potato and large-kernel corn.",
                history = "Fishermen on the Pacific coast have eaten fish cured in acidic juices for centuries. Limes arrived with the Spanish, and today Peru celebrates ceviche with its own national day on 28 June.",
                ingredients = listOf(
                    g(600, "Firm white fish, diced"),
                    n(10, "Limes, juiced"),
                    n(1, "Red onion, thinly sliced"),
                    n(1, "Ají limo or other hot chili"),
                    text("1 handful", "Fresh coriander"),
                    n(1, "Sweet potato, boiled"),
                    n(1, "Corn cob, boiled"),
                    text("To taste", "Salt"),
                ))
            dish("per-lomo-saltado", "Lomo saltado", Medium, 35, 4,
                about = "Strips of beef stir-fried over high heat with onion, tomato and soy sauce, served with fries and rice.",
                history = "Lomo saltado comes from the chifa kitchens of Chinese immigrants who arrived in Peru in the 19th century. It joins the wok technique with Peruvian ingredients.",
                ingredients = listOf(
                    g(500, "Beef sirloin, in strips"),
                    n(1, "Red onion, in wedges"),
                    n(2, "Tomatoes, in wedges"),
                    n(1, "Ají amarillo, in strips"),
                    tbsp(3, "Soy sauce"),
                    tbsp(1, "Red wine vinegar"),
                    g(500, "Potatoes, cut into fries"),
                    text("To serve", "White rice"),
                ))
            dish("per-aji-de-gallina", "Ají de gallina", Medium, 60, 4,
                about = "Shredded chicken in a creamy, mildly spicy yellow sauce of ají amarillo, bread and milk, served with rice, potato and egg.",
                history = "The dish descends from a colonial-era manjar blanco of chicken. Over time cooks added the native ají amarillo, which gives it its colour and gentle heat.",
                ingredients = listOf(
                    g(800, "Chicken breast"),
                    n(4, "Slices of white bread"),
                    ml(250, "Evaporated milk"),
                    tbsp(3, "Ají amarillo paste"),
                    n(1, "Onion, chopped"),
                    n(3, "Garlic cloves"),
                    g(50, "Walnuts or pecans"),
                    g(40, "Parmesan, grated"),
                ))
            dish("per-causa-limena", "Causa limeña", Easy, 45, 4,
                about = "Layers of cold mashed yellow potato seasoned with lime and ají amarillo, filled with chicken or tuna salad and avocado.",
                history = "Its name may come from the Quechua word kausay, \"sustenance\". A popular story links it to the war of independence, when it was sold to support the cause.",
                ingredients = listOf(
                    kg(1, "Yellow potatoes"),
                    n(3, "Limes, juiced"),
                    tbsp(2, "Ají amarillo paste"),
                    ml(60, "Vegetable oil"),
                    g(300, "Cooked chicken or tuna"),
                    tbsp(4, "Mayonnaise"),
                    n(2, "Avocados"),
                    text("To taste", "Salt"),
                ))
            dish("per-papa-huancaina", "Papa a la huancaína", Easy, 30, 4,
                about = "Boiled potatoes covered with a smooth, spicy cheese sauce, served cold on lettuce with egg and black olives.",
                history = "The dish is named after Huancayo, in the central Andes. It is said to have been sold to railway workers building the line from Lima to the highlands.",
                ingredients = listOf(
                    n(6, "Yellow potatoes, boiled"),
                    g(200, "Queso fresco"),
                    n(3, "Ají amarillo, seeded"),
                    ml(120, "Evaporated milk"),
                    n(4, "Saltine crackers"),
                    n(2, "Eggs, hard-boiled"),
                    n(8, "Black olives"),
                    text("To serve", "Lettuce leaves"),
                ))
        },
        country("MEX", "Mexico") {
            dish("mex-tacos-al-pastor", "Tacos al pastor", Medium, 60, 4,
                about = "Thin slices of pork marinated in chiles and achiote, cooked on a vertical spit and served on small corn tortillas with pineapple.",
                history = "Lebanese immigrants brought spit-roasted lamb to Puebla in the early 20th century. Mexican cooks swapped in pork and a chile marinade, and tacos al pastor were born in Mexico City.",
                ingredients = listOf(
                    kg(1, "Pork shoulder, thinly sliced"),
                    n(3, "Dried guajillo chiles"),
                    g(50, "Achiote paste"),
                    ml(120, "Pineapple juice"),
                    n(16, "Small corn tortillas"),
                    n(0.25, "Fresh pineapple"),
                    n(1, "White onion, chopped"),
                    text("To serve", "Coriander, lime, salsa"),
                ))
            dish("mex-guacamole", "Guacamole", Easy, 15, 4,
                about = "Ripe avocado mashed with lime, onion, chili and coriander. Fresh, simple and made just before eating.",
                history = "The Aztecs made ahuacamolli, an avocado sauce, long before the Spanish arrived. The word comes from Nahuatl ahuacatl (avocado) and molli (sauce).",
                ingredients = listOf(
                    n(3, "Ripe avocados"),
                    n(1, "Lime, juiced"),
                    n(0.5, "White onion, finely chopped"),
                    n(1, "Serrano chili, chopped"),
                    n(1, "Tomato, diced"),
                    text("1 handful", "Fresh coriander"),
                    text("To taste", "Salt"),
                ))
            dish("mex-chilaquiles", "Chilaquiles", Easy, 30, 4,
                about = "Fried tortilla chips simmered briefly in red or green salsa, topped with cream, cheese, onion and often a fried egg.",
                history = "Chilaquiles were a way to use up yesterday's tortillas. The name comes from Nahuatl chīlāquilitl, roughly \"herbs in chili\", and today it is a classic breakfast.",
                ingredients = listOf(
                    n(12, "Corn tortillas, cut in triangles"),
                    ml(500, "Green or red salsa"),
                    ml(100, "Mexican crema"),
                    g(100, "Queso fresco, crumbled"),
                    n(0.5, "White onion, in rings"),
                    n(4, "Eggs"),
                    text("For frying", "Vegetable oil"),
                ))
            dish("mex-pozole-rojo", "Pozole rojo", Medium, 90, 4,
                about = "A hearty soup of hominy and tender pork in a deep red broth of dried guajillo and ancho chiles. Each bowl is finished at the table with crunchy toppings.",
                history = "Pozole goes back to pre-Hispanic Mexico; its name comes from the Nahuatl word pozolli. Maize was sacred, and the dish was cooked for ceremonies. Today it is a festive dish, served above all around Independence Day in September.",
                ingredients = listOf(
                    kg(1, "Pork shoulder, in chunks"),
                    g(800, "Cooked hominy"),
                    n(4, "Dried guajillo chiles"),
                    n(2, "Dried ancho chiles"),
                    n(1, "White onion"),
                    n(4, "Garlic cloves"),
                    tsp(1, "Dried oregano"),
                    text("To taste", "Salt"),
                    text("To serve", "Cabbage, radishes, lime, tostadas"),
                ))
            dish("mex-mole-poblano", "Mole poblano", Hard, 180, 6,
                about = "A dark, glossy sauce of dried chiles, nuts, seeds, spices and a little chocolate, served over turkey or chicken.",
                history = "Legend places its invention in a convent in Puebla in the 17th century. Mole poblano mixes native chiles and cacao with spices from the Old World, and it is the dish of big celebrations.",
                ingredients = listOf(
                    kg(1.5, "Chicken or turkey pieces"),
                    n(6, "Dried mulato chiles"),
                    n(4, "Dried ancho chiles"),
                    n(4, "Dried pasilla chiles"),
                    g(50, "Almonds"),
                    g(30, "Sesame seeds"),
                    g(45, "Mexican chocolate"),
                    n(2, "Tomatoes"),
                    text("1 pinch", "Cinnamon, clove, anise"),
                ))
        },
        country("ITA", "Italy") {
            dish("ita-carbonara", "Spaghetti carbonara", Easy, 25, 4,
                about = "Spaghetti tossed with crisp guanciale, egg yolks, pecorino and black pepper into a silky sauce, without cream.",
                history = "Carbonara appeared in Rome after the Second World War. One theory says it was inspired by the bacon and eggs of American soldiers' rations.",
                ingredients = listOf(
                    g(400, "Spaghetti"),
                    g(150, "Guanciale, in strips"),
                    n(4, "Egg yolks"),
                    n(1, "Whole egg"),
                    g(80, "Pecorino romano, grated"),
                    text("To taste", "Black pepper"),
                ))
            dish("ita-pizza-margherita", "Pizza margherita", Medium, 120, 4,
                about = "A thin Neapolitan base with tomato, mozzarella and basil, baked as hot as your oven goes.",
                history = "In 1889 the Naples pizzaiolo Raffaele Esposito is said to have made this pizza for Queen Margherita, in the colours of the Italian flag.",
                ingredients = listOf(
                    g(500, "Flour, type 00"),
                    ml(325, "Water"),
                    g(3, "Dried yeast"),
                    g(12, "Salt"),
                    g(400, "Peeled tomatoes"),
                    g(250, "Mozzarella"),
                    text("1 handful", "Fresh basil"),
                    tbsp(2, "Olive oil"),
                ))
            dish("ita-risotto-milanese", "Risotto alla milanese", Medium, 40, 4,
                about = "Creamy rice slowly cooked in broth with saffron, finished with butter and parmesan. Golden and comforting.",
                history = "A Milan legend tells of a glassmaker's apprentice working on the cathedral who added saffron, used to colour glass, to a wedding risotto in 1574.",
                ingredients = listOf(
                    g(320, "Carnaroli rice"),
                    l(1.2, "Hot beef or chicken broth"),
                    text("1 pinch", "Saffron threads"),
                    n(1, "Onion, finely chopped"),
                    ml(100, "Dry white wine"),
                    g(60, "Butter"),
                    g(60, "Parmesan, grated"),
                ))
            dish("ita-lasagne", "Lasagne alla bolognese", Hard, 180, 6,
                about = "Sheets of fresh egg pasta layered with slow-cooked ragù, béchamel and parmesan, baked until bubbling.",
                history = "Bologna's ragù and fresh pasta come together in this Sunday dish of Emilia-Romagna. The bolognese version traditionally uses green spinach pasta.",
                ingredients = listOf(
                    g(500, "Fresh lasagne sheets"),
                    g(500, "Minced beef and pork"),
                    g(400, "Tomato passata"),
                    n(1, "Carrot, onion and celery, chopped"),
                    l(1, "Milk"),
                    g(80, "Butter"),
                    g(80, "Flour"),
                    g(120, "Parmesan, grated"),
                ))
            dish("ita-tiramisu", "Tiramisù", Easy, 30, 6,
                about = "Coffee-soaked ladyfingers layered with a mascarpone cream and dusted with cocoa. No baking, but it needs a night in the fridge.",
                history = "Tiramisù comes from the Veneto region and became famous in the 1970s and 80s. Its name means \"pick me up\".",
                ingredients = listOf(
                    g(500, "Mascarpone"),
                    n(4, "Eggs"),
                    g(100, "Sugar"),
                    g(300, "Ladyfingers"),
                    ml(300, "Strong coffee, cooled"),
                    tbsp(2, "Cocoa powder"),
                ))
        },
        country("CZE", "Czech Republic") {
            dish("cze-svickova", "Svíčková", Hard, 180, 6,
                about = "Beef sirloin braised with root vegetables, then served in a smooth, creamy vegetable sauce with bread dumplings, cranberries and whipped cream.",
                history = "Svíčková is the classic Sunday and wedding dish of Bohemia. The sauce comes from the Austro-Hungarian kitchen, where root vegetables and cream were everyday staples.",
                ingredients = listOf(
                    kg(1, "Beef sirloin"),
                    n(2, "Carrots"),
                    n(1, "Parsley root"),
                    n(0.25, "Celeriac"),
                    n(1, "Onion"),
                    ml(250, "Cream"),
                    text("1 pinch", "Allspice, bay leaf, peppercorns"),
                    text("To serve", "Bread dumplings, cranberries"),
                ))
            dish("cze-gulas", "Guláš", Medium, 150, 4,
                about = "Beef slowly stewed with lots of onion, sweet paprika and caraway until the sauce is thick and dark. Served with dumplings or bread.",
                history = "Goulash came from Hungarian herdsmen, but the Czech version is thicker and became a pub classic, often eaten with a beer.",
                ingredients = listOf(
                    kg(1, "Beef shin, in chunks"),
                    g(600, "Onions, chopped"),
                    tbsp(3, "Sweet paprika"),
                    tsp(1, "Caraway seeds"),
                    tbsp(2, "Tomato paste"),
                    n(3, "Garlic cloves"),
                    tsp(1, "Dried marjoram"),
                    tbsp(2, "Lard or oil"),
                ))
            dish("cze-veproknedlozelo", "Vepřo knedlo zelo", Medium, 120, 4,
                about = "Roast pork with caraway and garlic, bread dumplings and braised sauerkraut. Its name is just its three parts: pork, dumpling, cabbage.",
                history = "This is often called the Czech national dish. It is the heart of Sunday lunch in many Czech families.",
                ingredients = listOf(
                    kg(1.2, "Pork shoulder"),
                    tsp(2, "Caraway seeds"),
                    n(4, "Garlic cloves"),
                    g(500, "Sauerkraut"),
                    n(1, "Onion"),
                    tbsp(1, "Sugar"),
                    text("To serve", "Bread dumplings"),
                ))
            dish("cze-smazeny-syr", "Smažený sýr", Easy, 20, 4,
                about = "Thick slices of cheese, breaded and fried until golden outside and melting inside. Served with fries and tartar sauce.",
                history = "Fried cheese became a favourite in Czechoslovak canteens and street stands in the 1950s and 60s, and it is still on almost every pub menu.",
                ingredients = listOf(
                    g(400, "Edam cheese, in thick slices"),
                    g(60, "Flour"),
                    n(2, "Eggs, beaten"),
                    g(100, "Breadcrumbs"),
                    text("For frying", "Vegetable oil"),
                    text("To serve", "Tartar sauce, fries"),
                ))
            dish("cze-bramboraky", "Bramboráky", Easy, 40, 4,
                about = "Crispy potato pancakes with garlic and marjoram, fried in a little lard or oil.",
                history = "Potato pancakes are a country dish found across Central Europe. In Bohemia they are flavoured with marjoram and garlic and eaten at fairs and at home.",
                ingredients = listOf(
                    kg(1, "Potatoes, grated"),
                    n(2, "Eggs"),
                    g(100, "Flour"),
                    n(4, "Garlic cloves, crushed"),
                    tsp(2, "Dried marjoram"),
                    text("To taste", "Salt and pepper"),
                    text("For frying", "Lard or oil"),
                ))
        },
        country("JPN", "Japan") {
            dish("jpn-miso-soup", "Miso soup", Easy, 15, 4,
                about = "A light broth of dashi and miso with tofu, wakame seaweed and spring onion. It is part of an everyday Japanese meal.",
                history = "Miso arrived from China over a thousand years ago. Samurai carried it as a ration, and today miso soup is served with almost every home meal.",
                ingredients = listOf(
                    ml(800, "Dashi stock"),
                    tbsp(3, "Miso paste"),
                    g(200, "Silken tofu, diced"),
                    tbsp(1, "Dried wakame"),
                    n(2, "Spring onions, sliced"),
                ))
            dish("jpn-maki", "Maki sushi", Medium, 60, 4,
                about = "Seasoned rice and fillings rolled in nori seaweed and cut into rounds. Cucumber, avocado and salmon make an easy start.",
                history = "Sushi began as a way to preserve fish in fermented rice. Rolled maki became popular in the Edo period, when sushi turned into fast food in Tokyo.",
                ingredients = listOf(
                    g(400, "Sushi rice"),
                    ml(60, "Rice vinegar"),
                    tbsp(1, "Sugar"),
                    n(6, "Nori sheets"),
                    g(200, "Sushi-grade salmon"),
                    n(1, "Cucumber"),
                    n(1, "Avocado"),
                    text("To serve", "Soy sauce, wasabi, pickled ginger"),
                ))
            dish("jpn-shoyu-ramen", "Shoyu ramen", Hard, 240, 4,
                about = "Wheat noodles in a clear soy sauce broth, topped with pork, a soft marinated egg, nori and spring onion.",
                history = "Ramen came to Japan with Chinese cooks in the late 19th century. Shoyu ramen from Tokyo is one of the oldest styles.",
                ingredients = listOf(
                    kg(1, "Chicken bones"),
                    g(500, "Pork belly"),
                    ml(120, "Soy sauce"),
                    ml(60, "Mirin"),
                    g(500, "Fresh ramen noodles"),
                    n(4, "Eggs"),
                    n(4, "Spring onions"),
                    n(4, "Nori sheets"),
                ))
            dish("jpn-tonkatsu", "Tonkatsu", Medium, 35, 4,
                about = "Thick pork cutlets coated in panko and fried until crisp, served with shredded cabbage, rice and a sweet-savory sauce.",
                history = "Tonkatsu began as a Western-style dish in Tokyo restaurants around 1900. Cooks made it thicker and served it sliced, ready for chopsticks.",
                ingredients = listOf(
                    n(4, "Pork loin cutlets"),
                    g(60, "Flour"),
                    n(2, "Eggs, beaten"),
                    g(120, "Panko breadcrumbs"),
                    n(0.25, "White cabbage, shredded"),
                    ml(80, "Tonkatsu sauce"),
                    text("For frying", "Vegetable oil"),
                ))
            dish("jpn-okonomiyaki", "Okonomiyaki", Medium, 40, 4,
                about = "A savory pancake of cabbage and batter cooked on a griddle and topped with sauce, mayonnaise, bonito flakes and seaweed.",
                history = "Okonomi means \"what you like\". The dish spread after the Second World War, when flour was easier to get than rice. Osaka and Hiroshima each have their own style.",
                ingredients = listOf(
                    g(200, "Flour"),
                    ml(200, "Dashi stock"),
                    n(4, "Eggs"),
                    g(400, "Cabbage, finely shredded"),
                    g(150, "Pork belly, thinly sliced"),
                    ml(60, "Okonomiyaki sauce"),
                    tbsp(3, "Japanese mayonnaise"),
                    text("To serve", "Bonito flakes, aonori"),
                ))
        },
    )

    private val byCode: Map<CountryCode, Country> = countries.associateBy { it.code }

    fun country(code: CountryCode): Country? = byCode[code]

    // --- builders -------------------------------------------------------------------------

    private class CountryBuilder(val code: CountryCode) {
        val dishes = mutableListOf<Dish>()

        fun dish(
            id: String, name: String, difficulty: Difficulty, timeMinutes: Int, servings: Int,
            about: String, history: String, ingredients: List<Ingredient>,
        ) {
            dishes += Dish(id, code, name, difficulty, timeMinutes, servings, about, history, ingredients)
        }
    }

    private fun country(code: CountryCode, name: String, block: CountryBuilder.() -> Unit): Country =
        Country(code, name, CountryBuilder(code).apply(block).dishes.toList())

    private fun g(value: Int, name: String) = Ingredient(Amount.Measured(value.toDouble(), "g"), name)
    private fun ml(value: Int, name: String) = Ingredient(Amount.Measured(value.toDouble(), "ml"), name)
    private fun kg(value: Number, name: String) = Ingredient(Amount.Measured(value.toDouble(), "kg"), name)
    private fun l(value: Number, name: String) = Ingredient(Amount.Measured(value.toDouble(), "l"), name)
    private fun tsp(value: Number, name: String) = Ingredient(Amount.Measured(value.toDouble(), "tsp"), name)
    private fun tbsp(value: Number, name: String) = Ingredient(Amount.Measured(value.toDouble(), "tbsp"), name)
    private fun n(value: Number, name: String) = Ingredient(Amount.Measured(value.toDouble()), name)
    private fun text(label: String, name: String) = Ingredient(Amount.Text(label), name)
}

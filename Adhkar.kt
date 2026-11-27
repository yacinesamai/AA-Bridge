package dev.caraalink.home

data class Dhikr(val ar: String, val fr: String)

object Adhkar {
    private val list = listOf(
        Dhikr("أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ",
            "Je cherche refuge dans les paroles parfaites d'Allah contre le mal de ce qu'Il a créé."),
        Dhikr("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
            "Gloire et louange à Allah, gloire à Allah le Très Grand."),
        Dhikr("لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ",
            "Il n'y a de force ni de puissance qu'en Allah."),
        Dhikr("أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ",
            "Je demande pardon à Allah et je me repens à Lui."),
        Dhikr("سُبْحَانَ الَّذِي سَخَّرَ لَنَا هَذَا وَمَا كُنَّا لَهُ مُقْرِنِينَ وَإِنَّا إِلَى رَبِّنَا لَمُنْقَلِبُونَ",
            "Gloire à Celui qui a mis ceci à notre service alors que nous n'étions pas capables de le dominer, et c'est vers notre Seigneur que nous retournerons."),
        Dhikr("بِسْمِ اللَّهِ تَوَكَّلْتُ عَلَى اللَّهِ، وَلَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ",
            "Au nom d'Allah, je m'en remets à Allah ; il n'y a de force ni de puissance qu'en Allah."),
        Dhikr("اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
            "Ô Allah, prie et salue notre Prophète Muhammad."),
    )

    /** Changes every 30 minutes. */
    fun current(nowMillis: Long = System.currentTimeMillis()): Dhikr =
        list[((nowMillis / (30 * 60_000L)) % list.size).toInt()]
}

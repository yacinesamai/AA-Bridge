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
        Dhikr("سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلَا إِلَهَ إِلَّا اللَّهُ، وَاللَّهُ أَكْبَرُ",
            "Gloire à Allah, louange à Allah, il n'y a de divinité qu'Allah, et Allah est le Plus Grand."),
        Dhikr("لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",
            "Il n'y a de divinité qu'Allah, Seul, sans associé. À Lui la royauté, à Lui la louange, et Il est capable de toute chose."),
        Dhikr("اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَفْوَ وَالْعَافِيَةَ",
            "Ô Allah, je Te demande le pardon et la bonne santé."),
        Dhikr("رَبِّ اشْرَحْ لِي صَدْرِي وَيَسِّرْ لِي أَمْرِي",
            "Seigneur, ouvre-moi ma poitrine et facilite-moi ma tâche."),
        Dhikr("حَسْبِيَ اللَّهُ لَا إِلَهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ",
            "Allah me suffit ; il n'y a de divinité que Lui. En Lui je place ma confiance, et Il est le Seigneur du Trône immense."),
        Dhikr("بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ",
            "Au nom d'Allah, avec le nom duquel rien ne nuit, ni sur terre ni dans le ciel ; Il est l'Audient, l'Omniscient."),
        Dhikr("اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْهَمِّ وَالْحَزَنِ",
            "Ô Allah, je me réfugie auprès de Toi contre le souci et la tristesse."),
        Dhikr("سُبْحَانَكَ اللَّهُمَّ وَبِحَمْدِكَ، أَشْهَدُ أَنْ لَا إِلَهَ إِلَّا أَنْتَ، أَسْتَغْفِرُكَ وَأَتُوبُ إِلَيْكَ",
            "Gloire et louange à Toi, ô Allah. J'atteste qu'il n'y a de divinité que Toi. Je Te demande pardon et je me repens à Toi."),
    )

    /** Changes every 3 minutes; [shift] moves ahead when the driver taps the card. */
    fun current(nowMillis: Long = System.currentTimeMillis(), shift: Int = 0): Dhikr =
        list[Math.floorMod((nowMillis / (3 * 60_000L)).toInt() + shift, list.size)]
}

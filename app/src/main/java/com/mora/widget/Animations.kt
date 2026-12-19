package com.mora.widget

/**
 * Catalogue des animations livrées, une par situation. Pour en ajouter une :
 * déposer la vidéo sur fond vert dans art/videos/<id>.mp4, lancer
 * tools/build_animations.sh, puis l'inscrire ici.
 */
enum class BuiltInAnimation(
    val id: String, val layout: Int, val frameMs: Int = 100, val frameCount: Int = 50,
    /** La mise en page prolonge la dernière image au-delà de [frameCount]. */
    val holdsLastFrame: Boolean = false,
) {
    REPOS("repos", R.layout.avatar_repos, frameMs = 166, frameCount = 30),
    REVEIL("reveil", R.layout.avatar_reveil, frameCount = 39, holdsLastFrame = true),
    TRAVAIL("travail", R.layout.avatar_travail),
    ERREUR("erreur", R.layout.avatar_erreur),
    NEUTRE("neutre", R.layout.avatar_neutre),
    HEUREUSE("heureuse", R.layout.avatar_heureuse),
    EN_COLERE("en_colere", R.layout.avatar_en_colere),
    TRISTE("triste", R.layout.avatar_triste),
    SURPRISE("surprise", R.layout.avatar_surprise),
    JEU("jeu", R.layout.avatar_jeu),
    CREATION("creation", R.layout.avatar_creation);

    companion object {
        fun find(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/**
 * Situations dans lesquelles Mora joue une animation. [fallback] sert tant que
 * l'utilisateur n'en a pas choisi une autre.
 */
enum class Slot(val id: String, val fallback: BuiltInAnimation, val isEmotion: Boolean = false) {
    REST("repos", BuiltInAnimation.REPOS),
    WAKING("reveil", BuiltInAnimation.REVEIL),
    THINKING("travail", BuiltInAnimation.TRAVAIL),
    ERROR("erreur", BuiltInAnimation.ERREUR),
    NEUTRE("neutre", BuiltInAnimation.NEUTRE, true),
    HEUREUSE("heureuse", BuiltInAnimation.HEUREUSE, true),
    EN_COLERE("en_colere", BuiltInAnimation.EN_COLERE, true),
    TRISTE("triste", BuiltInAnimation.TRISTE, true),
    SURPRISE("surprise", BuiltInAnimation.SURPRISE, true),
    JEU("jeu", BuiltInAnimation.JEU, true),
    CREATION("creation", BuiltInAnimation.CREATION, true);

    companion object {
        fun find(id: String?) = entries.firstOrNull { it.id == id }
        val emotions get() = entries.filter { it.isEmotion }
    }
}

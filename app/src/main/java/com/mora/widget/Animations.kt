package com.mora.widget

/**
 * Catalogue des animations livrées. Pour en ajouter une : déposer
 * `assets/mora-<id>.gif`, l'ajouter à tools/extract_frames.sh, lancer le script,
 * puis l'inscrire ici.
 */
enum class BuiltInAnimation(val id: String, val layout: Int) {
    IDLE("idle", R.layout.avatar_idle),
    TRAVAIL("travail", R.layout.avatar_travail),
    CELEBRATION("celebration", R.layout.avatar_celebration),
    REVEIL("reveil", R.layout.avatar_reveil),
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
    REST("repos", BuiltInAnimation.IDLE),
    WAKING("reveil", BuiltInAnimation.REVEIL),
    THINKING("travail", BuiltInAnimation.TRAVAIL),
    ERROR("erreur", BuiltInAnimation.IDLE),
    NEUTRE("neutre", BuiltInAnimation.CELEBRATION, true),
    HEUREUSE("heureuse", BuiltInAnimation.CELEBRATION, true),
    EN_COLERE("en_colere", BuiltInAnimation.IDLE, true),
    TRISTE("triste", BuiltInAnimation.IDLE, true),
    SURPRISE("surprise", BuiltInAnimation.REVEIL, true),
    JEU("jeu", BuiltInAnimation.REVEIL, true),
    CREATION("creation", BuiltInAnimation.CREATION, true);

    companion object {
        fun find(id: String?) = entries.firstOrNull { it.id == id }
        val emotions get() = entries.filter { it.isEmotion }
    }
}

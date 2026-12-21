package uz.lexsim.app.ui

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import uz.lexsim.app.R

object Routes {
    const val HOME = "home"
    const val LEARN = "learn"
    const val CHAT = "chat"
    const val LAWS = "laws"
    const val SETTINGS = "settings"
    const val PROFILE = "profile"

    const val COURSE = "course/{course}"
    const val LESSON = "lesson/{course}/{lesson}"
    const val TOPIC = "topic/{topic}"
    const val CASES = "cases/{case}"
    const val ACT = "act/{act}"
    const val ARTICLE = "article/{article}"

    const val PROGRESS = "progress"
    const val SUBSCRIPTION = "subscription"
    const val FAVORITES = "favorites"
    const val DOCUMENTS = "documents"
    const val NOTIFICATIONS = "notifications"
    const val HISTORY = "history"

    fun course(id: String) = "course/$id"
    fun lesson(course: String, id: String) = "lesson/$course/$id"
    fun topic(name: String) = "topic/$name"
    fun cases(id: String) = "cases/$id"
    fun act(id: String) = "act/${Uri.encode(id)}"
    fun article(id: String) = "article/${Uri.encode(id)}"
}

enum class Tab(val route: String, @param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    HOME(Routes.HOME, R.string.tab_home, R.drawable.ic_home),
    LEARN(Routes.LEARN, R.string.tab_learn, R.drawable.ic_learn),
    CHAT(Routes.CHAT, R.string.tab_chat, R.drawable.ic_chat),
    LAWS(Routes.LAWS, R.string.tab_laws, R.drawable.ic_book),
    PROFILE(Routes.PROFILE, R.string.tab_profile, R.drawable.ic_user),
}

package com.prernamittal.teleprompter.core.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.prernamittal.teleprompter.app.TeleprompterApp

/** The app's shared objects, from anywhere in Compose. */
@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as TeleprompterApp).container

/** A screen's ViewModel, built with the app's shared objects. [key] separates ViewModels of the same class. */
@Composable
inline fun <reified VM : ViewModel> screenViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = appContainer()
    return viewModel(
        key = key,
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = create(container) as T
        }
    )
}

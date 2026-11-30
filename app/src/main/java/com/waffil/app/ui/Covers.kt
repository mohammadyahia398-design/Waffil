package com.waffil.app.ui

import java.io.File

/** Local titles keep their cover as a file; online titles keep the source's image URL. */
fun coverModel(path: String): Any =
    if (path.startsWith("http://") || path.startsWith("https://")) path else File(path)

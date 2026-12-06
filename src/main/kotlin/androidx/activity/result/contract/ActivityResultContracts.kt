package androidx.activity.result.contract

import android.net.Uri

/** The Android pickers, as desktop ones: a file dialog for choosing, the clipboard for "taking" a picture. */
sealed class Contract<I, O>

object ActivityResultContracts {
    class PickVisualMedia : Contract<androidx.activity.result.PickVisualMediaRequest, Uri?>() {
        sealed interface VisualMediaType
        object ImageOnly : VisualMediaType
    }
    class GetContent : Contract<String, Uri?>()
    /** On the desktop: the picture on the clipboard (a screenshot), written to the file the Uri names. */
    class TakePicture : Contract<Uri, Boolean>()
}

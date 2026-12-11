package id.cahayaislami.app;

import android.app.Activity;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;

import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import java.util.concurrent.Executor;

/**
 * Login Google native (Credential Manager). Google memblokir login OAuth di WebView,
 * jadi token ID diambil di sini lalu diteruskan ke Firebase di halaman web.
 */
final class GoogleAuth {
    interface Cb { void done(String idToken, String error); }

    private GoogleAuth() {}

    static void signIn(Activity a, String webClientId, Cb cb) {
        if (webClientId == null || webClientId.isEmpty()) { cb.done(null, "Web client ID kosong"); return; }
        Handler h = new Handler(Looper.getMainLooper());
        Executor ex = h::post;
        try {
            CredentialManager cm = CredentialManager.create(a);
            GetSignInWithGoogleOption opt = new GetSignInWithGoogleOption.Builder(webClientId).build();
            GetCredentialRequest req = new GetCredentialRequest.Builder().addCredentialOption(opt).build();
            cm.getCredentialAsync(a, req, new CancellationSignal(), ex,
                    new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                        @Override public void onResult(GetCredentialResponse r) {
                            Credential c = r.getCredential();
                            if (c instanceof CustomCredential
                                    && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(c.getType())) {
                                try {
                                    GoogleIdTokenCredential g = GoogleIdTokenCredential.createFrom(((CustomCredential) c).getData());
                                    cb.done(g.getIdToken(), null);
                                } catch (Exception e) {
                                    cb.done(null, "Token Google tidak valid");
                                }
                            } else {
                                cb.done(null, "Jenis akun tidak didukung");
                            }
                        }
                        @Override public void onError(GetCredentialException e) {
                            if (e instanceof GetCredentialCancellationException) cb.done(null, "cancel");
                            else cb.done(null, e.getClass().getSimpleName() + ": " + e.getMessage());
                        }
                    });
        } catch (Throwable t) {
            cb.done(null, "Login Google gagal: " + t.getMessage());
        }
    }
}

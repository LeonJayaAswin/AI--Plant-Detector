package garden.leaflens;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

final class Verification {
    static void install(){
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance());
        FirebaseAppCheck.getInstance().getAppCheckToken(false);
    }
}

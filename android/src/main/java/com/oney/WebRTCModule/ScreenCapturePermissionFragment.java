package com.oney.WebRTCModule;

import android.app.Activity;
import android.app.Fragment;
import android.content.Intent;

import androidx.annotation.Keep;

import java.util.function.BiConsumer;

/**
 * Android routes a framework fragment's result to that fragment, independently of the
 * Activity's request codes. This works with plain Activity hosts and needs no view.
 */
@Keep
@SuppressWarnings("deprecation")
public final class ScreenCapturePermissionFragment extends Fragment {
    private static final int REQUEST_CODE = 1;

    private BiConsumer<Activity, Intent> callback;

    static void launch(Activity activity, Intent intent, BiConsumer<Activity, Intent> callback) {
        ScreenCapturePermissionFragment fragment = new ScreenCapturePermissionFragment();
        fragment.setRetainInstance(true);
        activity.getFragmentManager().beginTransaction().add(fragment, null).commitNow();
        fragment.callback = callback;
        try {
            fragment.startActivityForResult(intent, REQUEST_CODE);
        } catch (RuntimeException e) {
            fragment.callback = null;
            fragment.remove();
            throw e;
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE) {
            complete(resultCode == Activity.RESULT_OK ? data : null);
            remove();
        }
    }

    @Override
    public void onDestroy() {
        // Retained fragments skip onDestroy during a configuration change.
        complete(null);
        super.onDestroy();
    }

    private void complete(Intent data) {
        if (callback != null) {
            callback.accept(getActivity(), data);
            callback = null;
        }
    }

    private void remove() {
        getFragmentManager().beginTransaction().remove(this).commitAllowingStateLoss();
    }
}

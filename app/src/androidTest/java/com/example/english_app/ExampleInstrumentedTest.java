package com.example.english_app;

import android.content.Context;
import android.content.Intent;
import android.widget.ScrollView;
import android.view.View;
import android.view.ViewGroup;

import androidx.test.core.app.ActivityScenario;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/**
 * Instrumented test, which will execute on an Android device.
 *
 * @see <a href="http://d.android.com/tools/testing">Testing documentation</a>
 */
@RunWith(AndroidJUnit4.class)
public class ExampleInstrumentedTest {
    @Test
    public void useAppContext() {
        // Context of the app under test.
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("com.example.english_app", appContext.getPackageName());
    }

    @Test
    public void homeTabsReserveThreeButtonNavigationBarSpace() {
        try (ActivityScenario<HomeActivity> scenario = ActivityScenario.launch(HomeActivity.class)) {
            scenario.onActivity(activity -> {
                assertRootReservesNavigationBar(activity);
                View tabs = (View) activity.findViewById(R.id.tabHome).getParent();
                assertViewAboveNavigationBar(activity, tabs);
            });
        }
    }

    @Test
    public void vocabularyContinueReservesThreeButtonNavigationBarSpace() {
        Intent intent = new Intent(ApplicationProvider.getApplicationContext(), VocabularyActivity.class);
        intent.putExtra(LessonDetailActivity.EXTRA_LESSON_JSON,
            "{\"vocabulary\":[{\"item_id\":\"word-1\",\"headword\":\"test\"}]}");
        try (ActivityScenario<VocabularyActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                assertRootReservesNavigationBar(activity);
                ScrollView scroll = findScrollView(activity.findViewById(android.R.id.content));
                assertNotNull("Vocabulary content should scroll to the continue button", scroll);
                scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                assertViewAboveNavigationBar(activity, activity.findViewById(R.id.vocabNext));
            });
        }
    }

    private void assertRootReservesNavigationBar(android.app.Activity activity) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        View root = content.getChildAt(0);
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(root);
        assertNotNull("Expected Android to report system bar insets", insets);
        int navigationBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
        assertTrue("Content root must reserve the bottom system navigation area",
            root.getPaddingBottom() >= navigationBottom);
    }

    private void assertViewAboveNavigationBar(android.app.Activity activity, View view) {
        View root = ((ViewGroup) activity.findViewById(android.R.id.content)).getChildAt(0);
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(root);
        int navigationBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
        int[] position = new int[2];
        view.getLocationOnScreen(position);
        int screenBottom = activity.getWindow().getDecorView().getHeight();
        assertTrue("View must end above the Android navigation bar",
            position[1] + view.getHeight() <= screenBottom - navigationBottom);
    }

    private ScrollView findScrollView(View view) {
        if (view instanceof ScrollView) return (ScrollView) view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            ScrollView result = findScrollView(group.getChildAt(index));
            if (result != null) return result;
        }
        return null;
    }
}

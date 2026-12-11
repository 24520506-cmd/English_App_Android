package com.example.english_app;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;
import android.widget.LinearLayout;
import com.example.english_app.api.HomeApi;
import com.example.english_app.api.AuthRepository;
import com.example.english_app.api.LearningAttemptStore;
import com.example.english_app.api.UserApi;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class HomeActivity extends UserSessionActivity {
    private final long delay = 130L, duration = 350L;
    private final List<HomeApi.LessonSummary> homeLessons = new ArrayList<>();
    private final LinkedHashMap<String, List<HomeApi.LessonSummary>> homeLessonsByTopic = new LinkedHashMap<>();
    private Map<String, String> homeTopicLabels = new LinkedHashMap<>();
    private List<String> selectedTopicIds = new ArrayList<>();
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_home);
        findViewById(R.id.cardReview).setOnClickListener(v -> openReview());
        findViewById(R.id.btnReview).setOnClickListener(v -> openReview());
        findViewById(R.id.tabReview).setOnClickListener(v -> openReview());
        findViewById(R.id.tabProgress).setOnClickListener(v -> openProgressScreen(ProgressRankingActivity.SCREEN_PROGRESS));
        findViewById(R.id.tabRanking).setOnClickListener(v -> openProgressScreen(ProgressRankingActivity.SCREEN_RANKING));
        findViewById(R.id.tabProfile).setOnClickListener(v ->
            startActivity(new Intent(this, ProfileUiActivity.class)));
        int[] blocks={R.id.tvHomeTitle,R.id.cardJourney,R.id.cardReview,R.id.topicJourneysContainer};
        if(Settings.Global.getFloat(getContentResolver(),"animator_duration_scale",1f)>0f){
            for(int i=0;i<blocks.length;i++){
                View v=findViewById(blocks[i]);v.setAlpha(0);v.setTranslationY(22*getResources().getDisplayMetrics().density);
                v.animate().alpha(1).translationY(0).setDuration(duration).setStartDelay(delay*i)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        }
    }
    @Override protected void onResume(){
        super.onResume();
        loadGreeting();
        loadHomePreferences();
        loadHomeProgress();
        loadHomeReviewStatus();
    }

    private void loadHomeProgress() {
        TextView streak = findViewById(R.id.tvStreak);
        AuthRepository.get(this).progressSummary(new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing()) return;
                String days = stringValue(response, "streak_days");
                streak.setText("🔥  " + (days == null ? "0" : days) + " ngày học liên tục");
            }
            @Override public void failure(String code, String message) {
                if (!isFinishing()) streak.setText("Chuỗi ngày học chưa tải được.");
            }
        });
    }

    private void loadHomeReviewStatus() {
        AuthRepository.get(this).reviewMilestones(new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                JsonElement items = response.get("items");
                com.google.gson.JsonArray milestones = items != null && items.isJsonArray()
                    ? items.getAsJsonArray() : new com.google.gson.JsonArray();
                int dueToday = 0;
                for (JsonElement item : milestones) {
                    if (item != null && item.isJsonObject()
                        && "due_today".equals(stringValue(item.getAsJsonObject(), "status"))) dueToday++;
                }
                if (ReviewReminderScheduler.isEnabled(HomeActivity.this)) {
                    ReviewReminderScheduler.schedule(HomeActivity.this, milestones);
                }
                if (isFinishing()) return;
                TextView summary = findViewById(R.id.tvReviewSummary);
                TextView description = findViewById(R.id.tvReviewDescription);
                TextView action = findViewById(R.id.btnReview);
                summary.setText(dueToday == 0 ? "Hôm nay chưa có mốc ôn" : "Có " + dueToday + " mốc ôn đến hạn");
                description.setText(dueToday == 0
                    ? "Lịch ôn sắp tới sẽ được cập nhật theo tiến độ học của bạn."
                    : "Mở lịch ôn để tiếp tục các bài đã đến hạn.");
                action.setText(dueToday == 0 ? "Xem lịch ôn  →" : "Ôn tập ngay  →");
            }
            @Override public void failure(String code, String message) {
                if (isFinishing()) return;
                ((TextView) findViewById(R.id.tvReviewSummary)).setText("Chưa tải được lịch ôn");
                ((TextView) findViewById(R.id.tvReviewDescription)).setText("Kiểm tra kết nối rồi mở lịch ôn để thử lại.");
                ((TextView) findViewById(R.id.btnReview)).setText("Thử mở lịch ôn  →");
            }
        });
    }
    private void loadGreeting() {
        TextView greeting = findViewById(R.id.tvHomeGreeting);
        AuthRepository.get(this).profile(new AuthRepository.Result<UserApi.Account>() {
            @Override public void success(UserApi.Account account) {
                if (isFinishing()) return;
                String name = account.profile == null ? null : account.profile.display_name;
                if (name == null || name.trim().isEmpty()) name = account.username;
                if (name == null || name.trim().isEmpty()) {
                    greeting.setText("Xin chào");
                } else {
                    greeting.setText("Xin chào, " + name.trim());
                }
            }

            @Override public void failure(String code, String message) {
                // Keep the neutral greeting if the profile is temporarily unavailable.
            }
        });
    }
    private void loadHomePreferences() {
        AuthRepository.get(this).bands(new AuthRepository.Result<HomeApi.BandsResult>() {
            @Override public void success(HomeApi.BandsResult response) {
                Map<String, String> labelsById = new LinkedHashMap<>();
                Map<String, String> idsByValue = new LinkedHashMap<>();
                if (response != null && response.bands != null) {
                    for (HomeApi.Band band : response.bands) {
                        if (band != null && band.id != null && band.label != null) {
                            labelsById.put(band.id, band.label);
                            labelsById.put(band.label, band.label);
                            idsByValue.put(band.id, band.id);
                            idsByValue.put(band.label, band.id);
                        }
                    }
                }
                loadHomeTopics(labelsById, idsByValue);
            }
            @Override public void failure(String code, String message) {
                loadHomeTopics(new LinkedHashMap<>(), new LinkedHashMap<>());
            }
        });
    }

    private void loadHomeTopics(Map<String, String> bandLabels, Map<String, String> bandIds) {
        AuthRepository.get(this).topics(new AuthRepository.Result<HomeApi.TopicsResult>() {
            @Override public void success(HomeApi.TopicsResult response) {
                Map<String, String> labelsById = new LinkedHashMap<>();
                if (response != null && response.topics != null) {
                    for (HomeApi.Topic topic : response.topics) {
                        if (topic != null && topic.id != null && topic.label != null) {
                            labelsById.put(topic.id, topic.label);
                        }
                    }
                }
                homeTopicLabels = labelsById;
                loadHomePreferences(bandLabels, bandIds, labelsById);
            }
            @Override public void failure(String code, String message) {
                loadHomePreferences(bandLabels, bandIds, new LinkedHashMap<>());
            }
        });
    }

    private void loadHomePreferences(Map<String, String> bandLabels,
                                     Map<String, String> bandIds,
                                     Map<String, String> topicLabels) {
        TextView summary = findViewById(R.id.tvHomePreferences);
        AuthRepository.get(this).preferences(
            new AuthRepository.Result<UserApi.LearnerPreferences>() {
                @Override public void success(UserApi.LearnerPreferences preferences) {
                    if (isFinishing() || preferences == null) return;
                    String band = preferences.band == null || preferences.band.trim().isEmpty()
                        ? "Chưa chọn" : bandLabels.containsKey(preferences.band)
                            ? bandLabels.get(preferences.band) : preferences.band;
                    List<String> topics = new ArrayList<>();
                    if (preferences.topic_ids != null) {
                        for (String topicId : preferences.topic_ids) {
                            topics.add(topicLabels.containsKey(topicId)
                                ? topicLabels.get(topicId) : topicId);
                        }
                    }
                    String topicText = topics.isEmpty()
                        ? "Chưa chọn" : android.text.TextUtils.join(", ", topics);
                    summary.setText("Mức học: " + band + "\nChủ đề ưu tiên: " + topicText);
                    selectedTopicIds = preferences.topic_ids == null
                        ? new ArrayList<>() : new ArrayList<>(preferences.topic_ids);
                    loadSuggestedLessons(preferences, bandIds);
                }

                @Override public void failure(String code, String message) {
                    if (!isFinishing()) {
                        summary.setText("Mức học và chủ đề chưa tải được. Mở Hồ sơ để thử lại.");
                        TextView status = findViewById(R.id.tvLessonsStatus);
                        if (status != null) status.setText("Chọn band và chủ đề trong Hồ sơ để tải bài học.");
                        selectedTopicIds.clear();
                        clearHomeLessons();
                    }
                }
            });
    }
    private void loadSuggestedLessons(UserApi.LearnerPreferences preferences,
                                      Map<String, String> bandIds) {
        TextView status = findViewById(R.id.tvLessonsStatus);
        LinearLayout list = findViewById(R.id.lessonListContainer);
        if (preferences.band == null || preferences.topic_ids == null || preferences.topic_ids.isEmpty()) {
            status.setText("Chọn band và ít nhất một chủ đề trong Hồ sơ để xem bài học.");
            clearHomeLessons();
            return;
        }
        list.removeAllViews();
        homeLessons.clear();
        homeLessonsByTopic.clear();
        ((LinearLayout) findViewById(R.id.topicJourneysContainer)).removeAllViews();
        LinkedHashMap<String, LinkedHashMap<String, HomeApi.LessonSummary>> collected = new LinkedHashMap<>();
        List<String> browseTopicIds = new ArrayList<>(preferences.topic_ids);
        for (String topicId : homeTopicLabels.keySet()) {
            if (!browseTopicIds.contains(topicId)) browseTopicIds.add(topicId);
        }
        for (String topicId : browseTopicIds) collected.put(topicId, new LinkedHashMap<>());
        status.setText("Đang tải bài học…");
        String bandId = bandIds.containsKey(preferences.band)
            ? bandIds.get(preferences.band) : preferences.band;
        loadLessonsForTopics(bandId, browseTopicIds, 0,
            collected, null);
    }

    private void loadLessonsForTopics(String band, List<String> topicIds, int index,
                                      LinkedHashMap<String, LinkedHashMap<String, HomeApi.LessonSummary>> collected,
                                      String lastError) {
        if (isFinishing()) return;
        if (index >= topicIds.size()) {
            renderSuggestedLessons(collected, lastError);
            return;
        }
        String topicId = topicIds.get(index);
        LinkedHashMap<String, HomeApi.LessonSummary> topicLessons = collected.get(topicId);
        if (topicLessons == null) {
            topicLessons = new LinkedHashMap<>();
            collected.put(topicId, topicLessons);
        }
        LinkedHashMap<String, HomeApi.LessonSummary> currentTopicLessons = topicLessons;
        AuthRepository.get(this).lessons(band, topicId,
            new AuthRepository.Result<List<HomeApi.LessonSummary>>() {
                @Override public void success(List<HomeApi.LessonSummary> lessons) {
                    if (lessons != null) {
                        int position = 0;
                        for (HomeApi.LessonSummary lesson : lessons) {
                            if (lesson == null) continue;
                            if (lesson.topic_id == null) lesson.topic_id = topicId;
                            String key = lesson.content_id != null ? lesson.content_id
                                : lesson.lesson_id != null ? lesson.lesson_id
                                : topicId + "_" + position;
                            currentTopicLessons.put(key, lesson);
                            position++;
                        }
                    }
                    loadLessonsForTopics(band, topicIds, index + 1, collected, lastError);
                }
                @Override public void failure(String code, String message) {
                    loadLessonsForTopics(band, topicIds, index + 1, collected, message);
                }
            });
    }

    private void renderSuggestedLessons(
            LinkedHashMap<String, LinkedHashMap<String, HomeApi.LessonSummary>> collected,
            String lastError) {
        if (isFinishing()) return;
        TextView status = findViewById(R.id.tvLessonsStatus);
        LinearLayout list = findViewById(R.id.lessonListContainer);
        list.removeAllViews();
        homeLessons.clear();
        homeLessonsByTopic.clear();

        List<String> displayTopicIds = new ArrayList<>(selectedTopicIds);
        for (String topicId : homeTopicLabels.keySet()) {
            if (!displayTopicIds.contains(topicId)) displayTopicIds.add(topicId);
        }
        int completedSuggestions = 0;
        for (String topicId : displayTopicIds) {
            LinkedHashMap<String, HomeApi.LessonSummary> topicResult = collected.get(topicId);
            List<HomeApi.LessonSummary> topicLessons = new ArrayList<>();
            List<HomeApi.LessonSummary> journeyLessons = new ArrayList<>();
            if (topicResult != null) {
                for (HomeApi.LessonSummary lesson : topicResult.values()) {
                    if (lesson == null || lesson.content_id == null || lesson.content_id.trim().isEmpty()) continue;
                    journeyLessons.add(lesson);
                    if ("completed".equals(lesson.status)) {
                        completedSuggestions++;
                        continue;
                    }
                    topicLessons.add(lesson);
                }
            }
            topicLessons.sort((first, second) -> Integer.compare(
                lessonPriority(first), lessonPriority(second)));
            homeLessons.addAll(topicLessons);
            journeyLessons.sort((first, second) -> Integer.compare(
                lessonPriority(first), lessonPriority(second)));
            homeLessonsByTopic.put(topicId, journeyLessons);
        }
        homeLessons.sort((first, second) -> Integer.compare(
            lessonPriority(first), lessonPriority(second)));

        if (homeLessons.isEmpty()) {
            status.setText(completedSuggestions > 0
                ? "Bạn đã hoàn thành các bài gợi ý hiện có. Bài chưa học sẽ hiện ở đây khi có nội dung mới."
                : lastError == null ? "Chưa có bài học cho band và chủ đề đã chọn." : lastError);
        } else {
            status.setText("Chạm vào bài học để xem nội dung và nghe audio.");
        }

        for (int lessonIndex = 0; lessonIndex < homeLessons.size(); lessonIndex++) {
            HomeApi.LessonSummary lesson = homeLessons.get(lessonIndex);
            TextView row = new TextView(HomeActivity.this);
            String title = lesson.title == null ? "Bài học" : lesson.title;
            String learnerStatus = lesson.status == null ? "not_started" : lesson.status;
            String statusLabel = "completed".equals(learnerStatus) ? "Đã hoàn thành"
                : "in_progress".equals(learnerStatus) ? "Đang học" : "Chưa bắt đầu";
            row.setText(title + "\n" + lesson.band + " · " + lesson.topic
                + (lesson.has_audio ? " · Có audio" : "") + "\n" + statusLabel);
            row.setTextColor(0xfff7f8ff);
            row.setTextSize(15);
            row.setPadding(dp(16), dp(14), dp(16), dp(14));
            row.setBackgroundResource(R.drawable.bg_home_card);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(10);
            list.addView(row, params);
            int index = lessonIndex;
            row.setOnClickListener(v -> openLessonAtIndex(index));
            animateEntry(row, lessonIndex);
        }
        renderTopicJourneys();
    }

    private int lessonPriority(HomeApi.LessonSummary lesson) {
        return lesson != null && "in_progress".equals(lesson.status) ? 0 : 1;
    }

    private void renderTopicJourneys() {
        LinearLayout container = findViewById(R.id.topicJourneysContainer);
        container.removeAllViews();
        List<String> displayTopicIds = new ArrayList<>(selectedTopicIds);
        for (String topicId : homeTopicLabels.keySet()) {
            if (!displayTopicIds.contains(topicId)) displayTopicIds.add(topicId);
        }
        for (String topicId : displayTopicIds) {
            List<HomeApi.LessonSummary> lessons = homeLessonsByTopic.get(topicId);
            renderTopicJourney(container, topicId, lessons == null ? new ArrayList<>() : lessons);
        }
    }

    private void renderTopicJourney(LinearLayout container, String topicId,
                                    List<HomeApi.LessonSummary> lessons) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sectionParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sectionParams.topMargin = dp(24);
        container.addView(section, sectionParams);

        TextView heading = new TextView(this);
        heading.setText("LỘ TRÌNH HỌC TẬP");
        heading.setTextColor(0xffc4cde8);
        heading.setTextSize(12);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        section.addView(heading);

        TextView title = new TextView(this);
        title.setText(homeTopicLabels.containsKey(topicId) ? homeTopicLabels.get(topicId) : topicId);
        title.setTextColor(0xfff9ca58);
        title.setTextSize(23);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(9);
        section.addView(title, titleParams);

        TextView description = new TextView(this);
        boolean hasAvailableLesson = false;
        for (HomeApi.LessonSummary lesson : lessons) {
            if (!"completed".equals(lesson.status)) {
                hasAvailableLesson = true;
                break;
            }
        }
        description.setText(lessons.isEmpty()
            ? "Chưa có bài học được xuất bản cho chủ đề này."
            : hasAvailableLesson ? "① Từ vựng  •  ② Nghe và viết"
            : "Bạn đã hoàn thành bài học hiện có. Bài mới sẽ xuất hiện khi được bổ sung.");
        description.setTextColor(0xffb8c4e1);
        description.setTextSize(13);
        LinearLayout.LayoutParams descriptionParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descriptionParams.topMargin = dp(5);
        section.addView(description, descriptionParams);

        HomeApi.LessonSummary selectedLesson = journeyLesson(lessons);
        boolean isCompleted = selectedLesson != null && "completed".equals(selectedLesson.status);
        TextView journeyStatus = new TextView(this);
        if (selectedLesson == null) {
            journeyStatus.setVisibility(View.GONE);
        } else if (isCompleted) {
            setJourneyStatus(journeyStatus, "✓  ĐÃ HOÀN THÀNH · 2/2 BƯỚC", 0xff75e5c2);
        } else if ("in_progress".equals(selectedLesson.status)) {
            setJourneyStatus(journeyStatus, "ĐANG TẢI TIẾN ĐỘ HỌC", 0xfff9ca58);
        } else {
            setJourneyStatus(journeyStatus, "SẴN SÀNG BẮT ĐẦU · 0/2 BƯỚC", 0xffc4cde8);
        }
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(10);
        section.addView(journeyStatus, statusParams);

        LearningPathView path = new LearningPathView(this);
        path.setLessonCount(2);
        path.setLessonAvailable(!lessons.isEmpty());
        path.setFirstLessonCompleted(isCompleted);
        path.setSecondLessonCompleted(isCompleted);
        path.setContentDescription("Lộ trình " + title.getText() + ". Có "
            + lessons.size() + " bài học, " + (isCompleted
                ? "đã hoàn thành cả 2 bước" : "đang ở bước từ vựng"));
        path.setOnLessonClickListener(stage -> openPathStage(topicId, lessons, stage));
        LinearLayout.LayoutParams pathParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(320));
        pathParams.topMargin = dp(6);
        section.addView(path, pathParams);
        if (selectedLesson != null && !isCompleted) {
            String attemptId = new LearningAttemptStore(this).attempt(selectedLesson.content_id);
            if (attemptId != null) {
                path.setLessonAvailable(false);
                AuthRepository.get(this).learningAttempt(selectedLesson.content_id, attemptId,
                    new AuthRepository.Result<JsonObject>() {
                        @Override public void success(JsonObject response) {
                            if (!isFinishing()) updateJourneyState(path, journeyStatus, response);
                        }
                        @Override public void failure(String code, String message) {
                            if (!isFinishing()) {
                                path.setLessonAvailable(true);
                                setJourneyStatus(journeyStatus,
                                    "CHƯA HOÀN THÀNH · CHẠM ĐỂ TIẾP TỤC", 0xfff9ca58);
                            }
                        }
                    });
            } else if ("in_progress".equals(selectedLesson.status)) {
                path.setLessonAvailable(false);
                AuthRepository.get(this).startLearningAttempt(selectedLesson.content_id,
                    new AuthRepository.Result<JsonObject>() {
                        @Override public void success(JsonObject response) {
                            if (isFinishing()) return;
                            String resumedAttemptId = stringValue(response, "attempt_id");
                            if (resumedAttemptId != null) {
                                new LearningAttemptStore(HomeActivity.this)
                                    .saveAttempt(selectedLesson.content_id, resumedAttemptId);
                            }
                            updateJourneyState(path, journeyStatus, response);
                        }
                        @Override public void failure(String code, String message) {
                            if (!isFinishing()) {
                                path.setLessonAvailable(true);
                                setJourneyStatus(journeyStatus,
                                    "CHƯA HOÀN THÀNH · CHẠM ĐỂ TIẾP TỤC", 0xfff9ca58);
                            }
                        }
                    });
            }
        }
        animateEntry(section, 0);
    }

    private void updateJourneyState(LearningPathView path, TextView statusView, JsonObject attempt) {
        JsonObject progress = attempt.has("progress") && attempt.get("progress").isJsonObject()
            ? attempt.getAsJsonObject("progress") : new JsonObject();
        boolean vocabularyDone = progress.has("vocabulary_completed")
            && progress.get("vocabulary_completed").getAsBoolean();
        boolean lessonDone = "completed".equals(stringValue(attempt, "status"));
        path.setFirstLessonCompleted(vocabularyDone || lessonDone);
        path.setSecondLessonCompleted(lessonDone);
        path.setLessonAvailable(true);
        if (lessonDone) {
            setJourneyStatus(statusView, "✓  ĐÃ HOÀN THÀNH · 2/2 BƯỚC", 0xff75e5c2);
        } else if (vocabularyDone) {
            setJourneyStatus(statusView, "ĐANG HỌC · 1/2 BƯỚC", 0xfff9ca58);
        } else {
            setJourneyStatus(statusView, "ĐANG HỌC · 0/2 BƯỚC", 0xfff9ca58);
        }
    }

    private void setJourneyStatus(TextView view, String label, int textColor) {
        view.setText(label);
        view.setTextColor(textColor);
        view.setTextSize(11);
        view.setTypeface(null, android.graphics.Typeface.BOLD);
        view.setPadding(dp(11), dp(7), dp(11), dp(7));
        GradientDrawable background = new GradientDrawable();
        background.setColor(textColor == 0xff75e5c2 ? 0x263fe0b4 : 0x263f5b9b);
        background.setCornerRadius(dp(18));
        view.setBackground(background);
    }

    private HomeApi.LessonSummary journeyLesson(List<HomeApi.LessonSummary> lessons) {
        if (lessons.isEmpty()) return null;
        for (HomeApi.LessonSummary lesson : lessons) {
            if (!"completed".equals(lesson.status)) return lesson;
        }
        return lessons.get(lessons.size() - 1);
    }

    private String stringValue(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : null;
    }

    private void animateEntry(View view, int index) {
        if (Settings.Global.getFloat(getContentResolver(), "animator_duration_scale", 1f) <= 0f) return;
        view.setAlpha(0f);
        view.setTranslationY(dp(12));
        view.animate().alpha(1f).translationY(0f).setDuration(duration)
            .setStartDelay(delay * index).setInterpolator(new DecelerateInterpolator()).start();
    }

    private void clearHomeLessons() {
        homeLessons.clear();
        homeLessonsByTopic.clear();
        ((LinearLayout) findViewById(R.id.lessonListContainer)).removeAllViews();
        renderTopicJourneys();
    }

    private void openLessonAtIndex(int index) {
        if (index < 0 || index >= homeLessons.size()) return;
        HomeApi.LessonSummary lesson = homeLessons.get(index);
        openLesson(lesson, lesson.topic_id);
    }

    private void openLesson(HomeApi.LessonSummary lesson, String topicId) {
        Intent intent = new Intent(this, LessonDetailActivity.class);
        intent.putExtra(LessonDetailActivity.EXTRA_CONTENT_ID, lesson.content_id);
        intent.putExtra(LessonDetailActivity.EXTRA_HAS_AUDIO, lesson.has_audio);
        if (topicId != null) intent.putExtra(LearningProgress.EXTRA_TOPIC_ID, topicId);
        startActivity(intent);
    }

    private void openPathStage(String topicId, List<HomeApi.LessonSummary> lessons, int stage) {
        HomeApi.LessonSummary lesson = journeyLesson(lessons);
        if (lesson == null) return;
        if (stage == 0) {
            openLesson(lesson, topicId);
            return;
        }
        AuthRepository.get(this).startLearningAttempt(lesson.content_id,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject attempt) {
                    if (isFinishing()) return;
                    String attemptId = stringValue(attempt, "attempt_id");
                    if (attemptId == null) return;
                    new LearningAttemptStore(HomeActivity.this).saveAttempt(lesson.content_id, attemptId);
                    JsonObject snapshot = attempt.has("lesson") && attempt.get("lesson").isJsonObject()
                        ? attempt.getAsJsonObject("lesson") : new JsonObject();
                    String step = stringValue(attempt, "current_step");
                    JsonObject progress = attempt.has("progress") && attempt.get("progress").isJsonObject()
                        ? attempt.getAsJsonObject("progress") : new JsonObject();
                    boolean vocabularyDone = progress.has("vocabulary_completed")
                        && progress.get("vocabulary_completed").getAsBoolean();
                    Class<?> target = !vocabularyDone ? VocabularyActivity.class
                        : "writing".equals(step) ? WritingActivity.class
                        : "completed".equals(step) ? LessonCompleteActivity.class : ListeningActivity.class;
                    Intent intent = new Intent(HomeActivity.this, target);
                    intent.putExtra(LessonDetailActivity.EXTRA_CONTENT_ID, lesson.content_id);
                    intent.putExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID, attemptId);
                    intent.putExtra(LessonDetailActivity.EXTRA_LESSON_JSON, snapshot.toString());
                    if (topicId != null) intent.putExtra(LearningProgress.EXTRA_TOPIC_ID, topicId);
                    startActivity(intent);
                }
                @Override public void failure(String code, String message) {
                    android.widget.Toast.makeText(HomeActivity.this,
                        message == null ? "Chưa mở được bước nghe và viết." : message,
                        android.widget.Toast.LENGTH_LONG).show();
                }
            });
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void openReview(){startActivity(new Intent(this,ReviewFlowActivity.class));}
    private void openProgressScreen(int screen){Intent intent=new Intent(this,ProgressRankingActivity.class);intent.putExtra(ProgressRankingActivity.EXTRA_SCREEN,screen);startActivity(intent);}
}

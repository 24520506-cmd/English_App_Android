package com.example.english_app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import com.example.english_app.api.AuthRepository;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ProgressRankingActivity extends UserSessionActivity {
    public static final String EXTRA_SCREEN = "screen";
    public static final String EXTRA_BACK_TO_PROFILE = "back_to_profile";
    public static final int SCREEN_PROGRESS = 0;
    public static final int SCREEN_HISTORY = 2;
    public static final int SCREEN_HISTORY_DETAIL = 3;
    public static final int SCREEN_RANKING = 4;
    private static final String STATE_SCREEN = "current_screen";
    private static final String STATE_PERIOD = "ranking_period";
    private static final String STATE_BACK_TO_PROFILE = "back_to_profile_state";
    private static final int[] LAYOUTS = {
        R.layout.activity_progress,
        R.layout.activity_activity,
        R.layout.activity_lesson_history,
        R.layout.activity_lesson_history_detail,
        R.layout.activity_ranking
    };
    private int screen;
    private int rankPeriod;
    private boolean backToProfile;
    private int historyPage;
    private JsonObject historyWritingSubmission;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { navigateBack(); }
        });
        getWindow().setStatusBarColor(0xff151932);
        getWindow().setNavigationBarColor(0xff151932);
        screen = state == null ? getIntent().getIntExtra(EXTRA_SCREEN, SCREEN_PROGRESS)
            : state.getInt(STATE_SCREEN, SCREEN_PROGRESS);
        rankPeriod = state == null ? 0 : Math.max(0,
            Math.min(2, state.getInt(STATE_PERIOD, 0)));
        backToProfile = state == null
            ? getIntent().getBooleanExtra(EXTRA_BACK_TO_PROFILE, false)
            : state.getBoolean(STATE_BACK_TO_PROFILE, false);
        show(Math.max(0, Math.min(LAYOUTS.length - 1, screen)));
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt(STATE_SCREEN, screen);
        outState.putInt(STATE_PERIOD, rankPeriod);
        outState.putBoolean(STATE_BACK_TO_PROFILE, backToProfile);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onResume() {
        super.onResume();
        updateLocalProgress();
    }

    private void show(int next) {
        screen = next;
        setContentView(LAYOUTS[screen]);
        bind(R.id.backLink, this::navigateBack);
        bind(R.id.openActivity, () -> show(1));
        bind(R.id.openHistory, () -> show(2));
        bind(R.id.openHistoryDetail, () -> show(SCREEN_HISTORY_DETAIL));
        bind(R.id.goProgress, () -> show(SCREEN_PROGRESS));
        bind(R.id.openWriting, () -> {
            String attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
            if (attemptId == null) return;
            Intent intent = new Intent(this, WritingFeedbackActivity.class);
            intent.putExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID, attemptId);
            String contentId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_CONTENT_ID);
            if (contentId != null) intent.putExtra(LessonDetailActivity.EXTRA_CONTENT_ID, contentId);
            if (historyWritingSubmission != null) {
                intent.putExtra(WritingFeedbackActivity.EXTRA_SUBMISSION_JSON,
                    historyWritingSubmission.toString());
            }
            startActivity(intent);
        });
        for (int i = 0; i < 3; i++) {
            final int selected = i;
            bind(new int[]{R.id.rank0, R.id.rank1, R.id.rank2}[i], () -> {
                rankPeriod = selected;
                updateRanking();
            });
        }
        bind(R.id.nav0, this::goHome);
        bind(R.id.nav1, this::goReview);
        bind(R.id.nav2, () -> show(SCREEN_PROGRESS));
        bind(R.id.nav3, () -> show(SCREEN_RANKING));
        bind(R.id.nav4, () -> {
            startActivity(new Intent(this, ProfileUiActivity.class));
            finish();
        });
        updateLocalProgress();
        updateRanking();
        updateBottomNavigation();
        animateEntrance();
        if (screen == SCREEN_HISTORY) loadHistoryPage();
        if (screen == SCREEN_HISTORY_DETAIL) loadHistoryAttempt();
        if (screen == 1) loadActivitySummary();
    }

    private void bind(int id, Runnable action) {
        View view = findViewById(id);
        if (view != null) view.setOnClickListener(v -> action.run());
    }

    private void updateLocalProgress() {
        if (screen != SCREEN_PROGRESS) return;
        setTextIfPresent(R.id.progressCompletion, "Đang tải tiến độ từ máy chủ…");
        AuthRepository.get(this).progressSummary(new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject data) {
                if (isFinishing() || screen != SCREEN_PROGRESS) return;
                int started = number(data, "started_lessons");
                int completed = number(data, "completed_lessons");
                int inProgress = number(data, "in_progress_lessons");
                int points = number(data, "total_points");
                int streak = number(data, "streak_days");
                int reviews = number(data, "completed_reviews");
                JsonObject listening = data.has("listening") && data.get("listening").isJsonObject()
                    ? data.getAsJsonObject("listening") : new JsonObject();
                String accuracy = listening.has("first_accuracy") && !listening.get("first_accuracy").isJsonNull()
                    ? listening.get("first_accuracy").getAsString() + "%" : "chưa có";
                setTextIfPresent(R.id.progressCompletion, "Đã bắt đầu " + started
                    + " bài · hoàn thành " + completed + " · đang học " + inProgress);
                setTextIfPresent(R.id.progressSteps, points + " điểm học tập · chuỗi " + streak
                    + " ngày · " + reviews + " lượt ôn hoàn thành · nghe lần đầu " + accuracy);
                setTextIfPresent(R.id.progressHeatmapCaption,
                    "Hoạt động theo múi giờ " + value(data, "timezone_id", "đã lưu trên tài khoản"));
            }
            @Override public void failure(String code, String message) {
                if (isFinishing() || screen != SCREEN_PROGRESS) return;
                setTextIfPresent(R.id.progressCompletion, message == null
                    ? "Không tải được tiến độ. Chạm để thử lại." : message);
                setTextIfPresent(R.id.progressSteps, "Tiến độ sẽ hiện sau khi máy chủ phản hồi.");
                TextView completion = findViewById(R.id.progressCompletion);
                if (completion != null) completion.setOnClickListener(v -> updateLocalProgress());
            }
        });
        View heatmap = findViewById(R.id.progressHeatmap);
        if (heatmap != null && heatmap.getParent() instanceof View) ((View) heatmap.getParent()).setVisibility(View.GONE);
    }

    private void loadActivitySummary() {
        setTextIfPresent(R.id.activitySummary, "Đang tải hoạt động…");
        AuthRepository.get(this).progressSummary(new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject data) {
                if (isFinishing() || screen != 1) return;
                setTextIfPresent(R.id.activityDescription,
                    "Tổng quan học tập theo " + value(data, "timezone_id", "múi giờ tài khoản"));
                setTextIfPresent(R.id.activitySummary, "Đã bắt đầu " + value(data, "started_lessons", "0")
                    + " bài · hoàn thành " + value(data, "completed_lessons", "0")
                    + " · đang học " + value(data, "in_progress_lessons", "0"));
                setTextIfPresent(R.id.activityStreak, value(data, "streak_days", "0")
                    + " ngày · hoạt động gần nhất " + value(data, "last_active_date", "chưa có"));
                setTextIfPresent(R.id.activityPoints, value(data, "total_points", "0") + " điểm học tập");
            }
            @Override public void failure(String code, String message) {
                if (isFinishing() || screen != 1) return;
                setTextIfPresent(R.id.activitySummary, message == null
                    ? "Không tải được hoạt động. Mở lại để thử lại." : message);
                setTextIfPresent(R.id.activityStreak, "Chuỗi ngày học chưa tải được.");
                setTextIfPresent(R.id.activityPoints, "Điểm học tập chưa tải được.");
            }
        });
    }

    private void loadHistoryPage() {
        LinearLayout column = findViewById(R.id.entranceColumn);
        if (column == null) return;
        View detail = findViewById(R.id.openHistoryDetail);
        if (detail != null) detail.setVisibility(View.GONE);
        for (int id : new int[] {R.id.localHistorySummary, R.id.localHistoryStep, R.id.localHistoryNote}) {
            View local = findViewById(id);
            if (local != null) local.setVisibility(View.GONE);
        }
        int index = detail == null ? column.getChildCount() : column.indexOfChild(detail);
        for (int i = column.getChildCount() - 1; i >= 0; i--) {
            Object tag = column.getChildAt(i).getTag();
            if ("server_history".equals(tag)) column.removeViewAt(i);
        }
        TextView loading = new TextView(this);
        loading.setTag("server_history"); loading.setText("Đang tải lịch sử…");
        loading.setTextColor(0xffc4cde8); loading.setPadding(0, 20, 0, 20);
        column.addView(loading, Math.min(index, column.getChildCount()));
        AuthRepository.get(this).learningHistory(historyPage, 50,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    if (isFinishing() || screen != SCREEN_HISTORY) return;
                    column.removeView(loading);
                    renderHistoryPage(column, Math.min(index, column.getChildCount()), response);
                }
                @Override public void failure(String code, String message) {
                    if (isFinishing() || screen != SCREEN_HISTORY) return;
                    loading.setText(message == null ? "Không tải được lịch sử học." : message);
                }
            });
    }

    private void renderHistoryPage(LinearLayout column, int index, JsonObject response) {
        LinearLayout list = new LinearLayout(this);
        list.setTag("server_history"); list.setOrientation(LinearLayout.VERTICAL);
        TextView pageTitle = new TextView(this);
        int page = response.has("page") ? response.get("page").getAsInt() : historyPage;
        int size = response.has("size") ? response.get("size").getAsInt() : 50;
        int total = response.has("total") ? response.get("total").getAsInt() : 0;
        pageTitle.setText(total + " lượt học");
        pageTitle.setTextColor(0xfff6c85e); pageTitle.setTextSize(13); pageTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        pageTitle.setPadding(0, dp(16), 0, dp(8)); list.addView(pageTitle);
        JsonElement rows = response.get("items");
        int count = 0;
        if (rows != null && rows.isJsonArray()) for (JsonElement element : rows.getAsJsonArray()) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject(); count++;
            LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(15), dp(13), dp(15), dp(13)); card.setBackgroundResource(R.drawable.pr_card_bg);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.topMargin = dp(8);
            list.addView(card, params);
            TextView title = new TextView(this); title.setText(value(item, "title", "Bài học"));
            title.setTextColor(0xfff7f8ff); title.setTextSize(15); title.setTypeface(null, android.graphics.Typeface.BOLD); card.addView(title);
            String rawStatus = value(item, "status", "");
            String status = "completed".equals(rawStatus) ? "Đã hoàn thành"
                : "in_progress".equals(rawStatus) ? "Đang học" : rawStatus;
            String step = "completed".equals(rawStatus) ? ""
                : historyStepLabel(value(item, "current_step", ""));
            String accuracy = value(item, "best_listening_accuracy", "");
            TextView meta = new TextView(this);
            meta.setText(status + (step.isEmpty() ? "" : " · " + step)
                + "\n" + formatHistoryDate(value(item, "started_at", "Thời gian chưa có"))
                + (accuracy.isEmpty() ? "" : "\nNghe tốt nhất " + accuracy + "%"));
            meta.setTextColor(0xffc4cde8); meta.setTextSize(12); meta.setPadding(0, dp(5), 0, 0); card.addView(meta);
            card.setClickable(true);
            card.setOnClickListener(v -> {
                Intent detail = new Intent(this, ProgressRankingActivity.class);
                detail.putExtra(EXTRA_SCREEN, SCREEN_HISTORY_DETAIL);
                detail.putExtra(LessonDetailActivity.EXTRA_CONTENT_ID, value(item, "content_id", ""));
                detail.putExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID, value(item, "attempt_id", ""));
                startActivity(detail);
            });
        }
        if (count == 0) {
            TextView empty = new TextView(this); empty.setText("Chưa có lượt học nào được lưu.");
            empty.setTextColor(0xffc4cde8); empty.setPadding(0, dp(14), 0, dp(14)); list.addView(empty);
        }
        LinearLayout paging = new LinearLayout(this); paging.setOrientation(LinearLayout.HORIZONTAL);
        Button previous = new Button(this); previous.setText("Trước"); previous.setEnabled(page > 0);
        previous.setOnClickListener(v -> { historyPage = Math.max(0, historyPage - 1); loadHistoryPage(); });
        Button next = new Button(this); next.setText("Tiếp"); next.setEnabled((page + 1) * size < total);
        next.setOnClickListener(v -> { historyPage++; loadHistoryPage(); });
        paging.addView(previous, new LinearLayout.LayoutParams(0, dp(48), 1));
        paging.addView(next, new LinearLayout.LayoutParams(0, dp(48), 1));
        list.addView(paging);
        column.addView(list, Math.min(index, column.getChildCount()));
    }

    private String value(JsonObject object, String key, String fallback) {
        JsonElement item = object.get(key);
        return item == null || item.isJsonNull() || item.getAsString().isEmpty() ? fallback : item.getAsString();
    }

    private String historyStepLabel(String step) {
        switch (step) {
            case "vocabulary": return "Từ vựng";
            case "listening": return "Nghe";
            case "writing": return "Viết";
            case "listening_writing": return "Nghe và viết";
            case "completed": return "Hoàn thành";
            default: return step;
        }
    }

    private String formatHistoryDate(String timestamp) {
        if (timestamp == null || timestamp.trim().isEmpty()) return "Thời gian chưa có";
        String normalized = timestamp.trim().replaceFirst("(\\.\\d{3})\\d+(?=Z|[+-]\\d{2}:?\\d{2}$)", "$1");
        String[] patterns = {
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
            "yyyy-MM-dd'T'HH:mm:ss"
        };
        Date parsed = null;
        for (String pattern : patterns) {
            SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.US);
            parser.setLenient(false);
            ParsePosition position = new ParsePosition(0);
            Date candidate = parser.parse(normalized, position);
            if (candidate != null && position.getIndex() == normalized.length()) {
                parsed = candidate;
                break;
            }
        }
        if (parsed == null) {
            String fallback = normalized.replace('T', ' ').replaceFirst("Z$", "");
            return fallback.length() > 16 ? fallback.substring(0, 16) : fallback;
        }
        return android.text.format.DateFormat.getDateFormat(this).format(parsed)
            + " · " + android.text.format.DateFormat.getTimeFormat(this).format(parsed);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private void loadHistoryAttempt() {
        historyWritingSubmission = null;
        View openWriting = findViewById(R.id.openWriting);
        if (openWriting != null) openWriting.setVisibility(View.GONE);
        View resume = findViewById(R.id.resumeHistoryAttempt);
        resume.setVisibility(View.GONE);
        String contentId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_CONTENT_ID);
        String attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
        if (contentId == null || attemptId == null || attemptId.isEmpty()) {
            setTextIfPresent(R.id.historyDetailStatus, "KHÔNG CÓ LƯỢT HỌC");
            setTextIfPresent(R.id.historyDetailSubtitle, "Chọn một lượt trong lịch sử để xem chi tiết.");
            return;
        }
        setTextIfPresent(R.id.historyDetailSubtitle, "Đang tải chi tiết lượt học…");
        AuthRepository.get(this).learningAttempt(contentId, attemptId,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    if (isFinishing() || screen != SCREEN_HISTORY_DETAIL) return;
                    String status = value(response, "status", "in_progress");
                    boolean revoked = response.has("content_revoked")
                        && response.get("content_revoked").getAsBoolean();
                    setTextIfPresent(R.id.historyDetailStatus,
                        revoked ? "PHIÊN BẢN ĐÃ THU HỒI"
                            : "completed".equals(status) ? "ĐÃ HOÀN THÀNH" : "ĐANG HỌC");
                    if ("in_progress".equals(status) && !revoked) {
                        resume.setVisibility(View.VISIBLE);
                        resume.setOnClickListener(v -> {
                            Intent lessonDetail = new Intent(ProgressRankingActivity.this, LessonDetailActivity.class);
                            lessonDetail.putExtra(LessonDetailActivity.EXTRA_CONTENT_ID, contentId);
                            startActivity(lessonDetail);
                        });
                    }
                    JsonObject lesson = response.has("lesson") && response.get("lesson").isJsonObject()
                        ? response.getAsJsonObject("lesson") : new JsonObject();
                    setTextIfPresent(R.id.historyDetailSubtitle, value(lesson, "title", "Bài học"));
                    JsonArray vocabulary = lesson.has("vocabulary") && lesson.get("vocabulary").isJsonArray()
                        ? lesson.getAsJsonArray("vocabulary") : new JsonArray();
                    JsonObject progress = response.has("progress") && response.get("progress").isJsonObject()
                        ? response.getAsJsonObject("progress") : new JsonObject();
                    setTextIfPresent(R.id.historyWordsBody, vocabulary.size() + " từ/cụm từ · đã xem "
                        + value(progress, "vocabulary_seen", "0"));
                    JsonArray submissions = response.has("listening_submissions") && response.get("listening_submissions").isJsonArray()
                        ? response.getAsJsonArray("listening_submissions") : new JsonArray();
                    if (submissions.isEmpty()) setTextIfPresent(R.id.historyListeningBody, "Chưa nộp bài nghe.");
                    else {
                        JsonObject latest = submissions.get(submissions.size() - 1).getAsJsonObject();
                        setTextIfPresent(R.id.historyListeningBody, value(latest, "correct", "0") + "/"
                            + value(latest, "total", "0") + " câu · độ chính xác " + value(latest, "accuracy", "—") + "%");
                    }
                    JsonObject writing = response.has("writing_submission") && response.get("writing_submission").isJsonObject()
                        ? response.getAsJsonObject("writing_submission") : null;
                    if (writing == null) setTextIfPresent(R.id.historyWritingBody, "Chưa nộp bài viết.");
                    else {
                        historyWritingSubmission = writing;
                        setTextIfPresent(R.id.historyWritingBody, "Đã nộp · "
                            + writingFeedbackStatusLabel(value(writing, "feedback_status", "")));
                    }
                    findViewById(R.id.openWriting).setVisibility(writing == null ? View.GONE : View.VISIBLE);
                    loadMilestonesForAttempt(attemptId);
                }
                @Override public void failure(String code, String message) {
                    setTextIfPresent(R.id.historyDetailSubtitle, message == null ? "Không tải được chi tiết." : message);
                }
            });
    }

    private String writingFeedbackStatusLabel(String status) {
        switch (status) {
            case "queued": return "đang chờ nhận xét AI";
            case "processing": return "AI đang tạo nhận xét";
            case "ready": return "đã có nhận xét AI";
            case "retryable_error": return "AI đang tự thử lại · chưa có nhận xét";
            case "deferred_quota": return "đang chờ lượt nhận xét AI";
            case "failed": return "nhận xét AI thất bại";
            case "not_configured": return "dịch vụ nhận xét AI chưa được cấu hình";
            default: return status.isEmpty() ? "đang chờ nhận xét AI" : status;
        }
    }

    private void loadMilestonesForAttempt(String attemptId) {
        AuthRepository.get(this).reviewMilestones(new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing() || screen != SCREEN_HISTORY_DETAIL) return;
                JsonArray items = response.has("items") && response.get("items").isJsonArray()
                    ? response.getAsJsonArray("items") : new JsonArray();
                StringBuilder text = new StringBuilder();
                for (JsonElement element : items) if (element.isJsonObject()) {
                    JsonObject item = element.getAsJsonObject();
                    if (!attemptId.equals(value(item, "source_attempt_id", ""))) continue;
                    if (text.length() > 0) text.append("\n");
                    text.append("D+").append(value(item, "milestone_day", "?"))
                        .append(" · ").append(value(item, "due_local_date", ""))
                        .append(" · ").append(value(item, "status", ""));
                }
                setTextIfPresent(R.id.historyReviewBody,
                    text.length() == 0 ? "Chưa có mốc ôn." : text.toString());
            }
            @Override public void failure(String code, String message) {
                setTextIfPresent(R.id.historyReviewBody, "Không tải được lịch ôn.");
            }
        });
    }

    private void setTextIfPresent(int id, String text) {
        TextView view = findViewById(id);
        if (view != null) view.setText(text);
    }

    private void updateRanking() {
        if (screen != SCREEN_RANKING) return;
        String[] periods = {"tuần này", "tháng này", "toàn thời gian"};
        String[] apiPeriods = {"week", "month", "all_time"};
        final int requestedPeriod = rankPeriod;
        setTextIfPresent(R.id.rankingPeriodTitle, "✦ Xếp hạng " + periods[rankPeriod]);
        setTextIfPresent(R.id.rankingNote, "Đang tải bảng xếp hạng…");
        LinearLayout rows = findViewById(R.id.rankingList);
        if (rows != null) rows.removeAllViews();
        AuthRepository.get(this).ranking(apiPeriods[rankPeriod], 0, 50,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    if (isFinishing() || screen != SCREEN_RANKING || rankPeriod != requestedPeriod) return;
                    JsonArray items = response.has("items") && response.get("items").isJsonArray()
                        ? response.getAsJsonArray("items") : new JsonArray();
                    if (rows != null) rows.removeAllViews();
                    boolean hasMe = false;
                    JsonObject me = null;
                    java.util.HashSet<String> renderedProfiles = new java.util.HashSet<>();
                    for (JsonElement element : items) {
                        if (!element.isJsonObject()) continue;
                        JsonObject item = element.getAsJsonObject();
                        String profileId = value(item, "public_profile_id", "");
                        if (!profileId.isEmpty() && !renderedProfiles.add(profileId)) continue;
                        boolean isMe = item.has("is_me") && item.get("is_me").getAsBoolean();
                        hasMe |= isMe;
                        if (isMe) me = item;
                        addRankingRow(rows, item);
                    }
                    setTextIfPresent(R.id.rankingNote, items.size() == 0
                        ? "Chưa có người học được xếp hạng trong kỳ này."
                        : "Điểm phản ánh khối lượng học; độ chính xác nghe chỉ để tham khảo.");
                    View card = findViewById(R.id.currentUserRankCard);
                    if (card != null) card.setVisibility(hasMe ? View.VISIBLE : View.GONE);
                    if (me != null) {
                        setTextIfPresent(R.id.currentRankTitle, "Hạng của bạn · #" + value(me, "rank", "—"));
                        String accuracy = value(me, "first_listening_accuracy", "—");
                        setTextIfPresent(R.id.currentRankDetails, value(me, "points", "0")
                            + " điểm · nghe lần đầu " + accuracy + ("—".equals(accuracy) ? "" : "%"));
                    }
                }
                @Override public void failure(String code, String message) {
                    if (isFinishing() || screen != SCREEN_RANKING || rankPeriod != requestedPeriod) return;
                    setTextIfPresent(R.id.rankingNote, message == null ? "Không tải được bảng xếp hạng." : message);
                    Toast.makeText(ProgressRankingActivity.this,
                        "Chạm vào kỳ xếp hạng để thử tải lại.", Toast.LENGTH_SHORT).show();
                }
            });
        int[] buttons = {R.id.rank0, R.id.rank1, R.id.rank2};
        for (int i = 0; i < buttons.length; i++) {
            Button button = findViewById(buttons[i]);
            button.setBackgroundResource(i == rankPeriod
                ? R.drawable.pr_button_bg : R.drawable.pr_tab_bg);
            button.setBackgroundTintList(null);
            button.setTextColor(getColor(i == rankPeriod
                ? R.color.pr_bg : R.color.pr_white));
            button.setSelected(i == rankPeriod);
        }
    }

    private void addRankingRow(LinearLayout rows, JsonObject item) {
        if (rows == null) return;
        TextView row = new TextView(this);
        String displayName = value(item, "name", "Người học");
        row.setText("#" + value(item, "rank", "—") + "  " + displayName
            + "\n" + value(item, "points", "0") + " điểm"
            + accuracySuffix(item));
        row.setTextColor(0xfff7f8ff); row.setTextSize(14);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackgroundResource(R.drawable.pr_tab_bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(6); rows.addView(row, params);
        if (!item.has("is_me") || !item.get("is_me").getAsBoolean()) {
            String profileId = value(item, "public_profile_id", "");
            if (!profileId.isEmpty()) row.setOnLongClickListener(v -> {
                reportPublicName(profileId); return true;
            });
        }
    }

    private void reportPublicName(String profileId) {
        String[] labels = {"Tên không phù hợp", "Mạo danh", "Thông tin cá nhân", "Khác"};
        String[] reasons = {"inappropriate", "impersonation", "personal_information", "other"};
        new AlertDialog.Builder(this).setTitle("Báo cáo tên hiển thị")
            .setItems(labels, (dialog, selected) -> {
                EditText details = new EditText(this); details.setHint("Chi tiết (không bắt buộc)");
                new AlertDialog.Builder(this).setTitle("Chi tiết báo cáo").setView(details)
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Gửi", (d, which) -> AuthRepository.get(this)
                        .reportPublicName(profileId, reasons[selected], details.getText().toString().trim(),
                            new AuthRepository.Result<JsonObject>() {
                                @Override public void success(JsonObject response) {
                                    Toast.makeText(ProgressRankingActivity.this, "Đã gửi báo cáo.", Toast.LENGTH_SHORT).show();
                                }
                                @Override public void failure(String code, String message) {
                                    Toast.makeText(ProgressRankingActivity.this, message, Toast.LENGTH_LONG).show();
                                }
                            })).show();
            }).setNegativeButton("Đóng", null).show();
    }

    private String accuracySuffix(JsonObject item) {
        JsonElement accuracy = item.get("first_listening_accuracy");
        return accuracy == null || accuracy.isJsonNull() ? "" : " · nghe " + accuracy.getAsString() + "%";
    }

    private int number(JsonObject object, String key) {
        try { return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsInt() : 0; }
        catch (Exception ignored) { return 0; }
    }

    private void updateBottomNavigation() {
        int selected = screen == SCREEN_RANKING ? 3 : 2;
        int[] buttons = {R.id.nav0, R.id.nav1, R.id.nav2, R.id.nav3, R.id.nav4};
        for (int i = 0; i < buttons.length; i++) {
            Button button = findViewById(buttons[i]);
            if (button == null) continue;
            button.setBackgroundResource(i == selected
                ? R.drawable.pr_mint_bg : R.drawable.pr_tab_bg);
            button.setBackgroundTintList(null);
            button.setTextColor(getColor(i == selected
                ? R.color.pr_bg : R.color.pr_white));
            button.setSelected(i == selected);
        }
    }

    private void goHome() {
        Intent home = new Intent(this, HomeActivity.class);
        home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(home);
        finish();
    }

    private void goReview() {
        startActivity(new Intent(this, ReviewFlowActivity.class));
        finish();
    }

    private void animateEntrance() {
        LinearLayout column = findViewById(R.id.entranceColumn);
        if (column == null || Settings.Global.getFloat(getContentResolver(),
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return;
        float offset = 16 * getResources().getDisplayMetrics().density;
        for (int i = 0; i < column.getChildCount(); i++) {
            View child = column.getChildAt(i);
            if (child.getId() == R.id.backLink) continue;
            child.setAlpha(0f);
            child.setTranslationY(offset);
            child.animate().alpha(1f).translationY(0f)
                .setStartDelay(Math.min(i, 8) * 60L).setDuration(300L)
                .setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private void navigateBack() {
        if (screen == 3) show(2);
        else if (screen == SCREEN_HISTORY && backToProfile) finish();
        else if (screen == 1 || screen == 2) show(SCREEN_PROGRESS);
        else finish();
    }
}

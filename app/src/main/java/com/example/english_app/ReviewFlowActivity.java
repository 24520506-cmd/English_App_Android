package com.example.english_app;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;

import com.example.english_app.api.AuthRepository;
import com.example.english_app.api.LearningAttemptStore;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server-backed review milestones and review attempts. */
public class ReviewFlowActivity extends UserSessionActivity {
    public static final String EXTRA_PAGE = "review_page";
    private static final String STATE_PAGE = "review_page_state";
    private static final String STATE_SOURCE = "review_source_attempt";
    private static final String STATE_ATTEMPT = "review_attempt_id";
    private static final String STATE_TITLE = "review_lesson_title";

    private final Set<String> seenVocabulary = new HashSet<>();
    private String sourceAttemptId, reviewAttemptId;
    private String lessonTitle;
    private JsonObject attempt = new JsonObject();
    private JsonObject submissionResult;
    private JsonArray vocabulary = new JsonArray();
    private int page;
    private boolean submitting;
    private TextView status;
    private LinearLayout column;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { navigateBack(); }
        });
        getWindow().setStatusBarColor(0xff151932);
        getWindow().setNavigationBarColor(0xff151932);
        page = state == null ? 0 : state.getInt(STATE_PAGE, 0);
        sourceAttemptId = state == null ? null : state.getString(STATE_SOURCE);
        reviewAttemptId = state == null ? null : state.getString(STATE_ATTEMPT);
        lessonTitle = state == null ? null : state.getString(STATE_TITLE);
        showPage(page);
        if (reviewAttemptId != null && page > 0 && page < 6) loadAttempt(page);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt(STATE_PAGE, page);
        out.putString(STATE_SOURCE, sourceAttemptId);
        out.putString(STATE_ATTEMPT, reviewAttemptId);
        out.putString(STATE_TITLE, lessonTitle);
        super.onSaveInstanceState(out);
    }

    private void showPage(int next) {
        page = next;
        setContentView(R.layout.activity_review);
        column = findViewById(R.id.contentColumn);
        column.removeAllViews();
        TextView back = text("‹  Quay lại", 14, 0xff77e5c2, true);
        back.setPadding(0, dp(8), 0, dp(8));
        back.setOnClickListener(v -> navigateBack());
        column.addView(back);
        if (page == 0) renderMilestones();
        else if (page == 1) renderDetail();
        else if (page >= 2 && page <= 4) renderVocabulary();
        else if (page == 5) renderResult();
        else renderReviewHistory();
    }

    private void renderMilestones() {
        addTitle("Ôn tập");
        addBody("Chọn một bài đã học để ôn lại.");
        status = addBody("Đang tải lịch ôn…");
        AuthRepository.get(this).reviewMilestones(new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing() || page != 0) return;
                column.removeView(status);
                JsonArray items = array(response, "items");
                ReviewReminderScheduler.schedule(ReviewFlowActivity.this, items);
                ReviewReminderScheduler.requestPermissionIfNeeded(ReviewFlowActivity.this, items);
                Map<String, JsonObject> lessons = new LinkedHashMap<>();
                for (JsonElement value : items) {
                    if (!value.isJsonObject()) continue;
                    JsonObject item = value.getAsJsonObject();
                    String source = string(item, "source_attempt_id");
                    String state = string(item, "status");
                    if (source == null || "revoked".equals(state)) continue;
                    if ("due_today".equals(state)) lessons.put(source, item);
                    else lessons.putIfAbsent(source, item);
                }
                if (lessons.isEmpty()) addBody("Hoàn thành một bài học để có bài ôn.");
                for (Map.Entry<String, JsonObject> entry : lessons.entrySet()) {
                    JsonObject item = entry.getValue();
                    LinearLayout card = card();
                    String title = value(item, "lesson_title", "Bài đã học");
                    TextView open = button(title + "  →");
                    open.setOnClickListener(v -> {
                        lessonTitle = title;
                        startReview(entry.getKey());
                    });
                    card.addView(open);
                    if ("due_today".equals(string(item, "status"))) {
                        card.addView(text("Mốc D+" + string(item, "milestone_day") + " đến hạn hôm nay",
                            13, statusColor("due_today"), true));
                    }
                    column.addView(card);
                }
                TextView history = button("Xem lịch sử ôn");
                history.setOnClickListener(v -> loadReviewHistory());
                column.addView(history);
            }
            @Override public void failure(String code, String message) {
                if (isFinishing() || page != 0) return;
                status.setText(message == null ? "Không tải được lịch ôn." : message);
                status.setOnClickListener(v -> showPage(0));
            }
        });
    }

    private void startReview(String sourceId) {
        sourceAttemptId = sourceId;
        status = addBody("Đang mở lượt ôn…");
        AuthRepository.get(this).startReview(sourceId, new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing()) return;
                reviewAttemptId = string(response, "review_attempt_id");
                attempt = response;
                restoreSeenDrafts();
                if (reviewAttemptId == null) {
                    status.setText("Máy chủ chưa trả mã lượt ôn. Chạm để thử lại.");
                    status.setOnClickListener(v -> startReview(sourceId));
                    return;
                }
                if (object(response, "submission") != null) {
                    submissionResult = object(response, "submission");
                    showPage(5);
                } else showPage(1);
            }
            @Override public void failure(String code, String message) {
                status.setText(message == null ? "Không mở được lượt ôn." : message);
            }
        });
    }

    private void loadAttempt(int returnPage) {
        AuthRepository.get(this).reviewAttempt(reviewAttemptId, new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing()) return;
                attempt = response;
                restoreSeenDrafts();
                if (object(response, "submission") != null) {
                    submissionResult = object(response, "submission");
                    showPage(5);
                } else showPage(returnPage == 1 ? 1 : 2);
            }
            @Override public void failure(String code, String message) {
                if (!isFinishing()) {
                    showPage(0);
                    addBody(message == null ? "Không khôi phục được lượt ôn." : message);
                }
            }
        });
    }

    private void renderDetail() {
        addTitle("Chi tiết ôn tập");
        addBody("Bài học: " + value(attempt, "lesson_title",
            lessonTitle == null ? "Bài đã hoàn thành" : lessonTitle));
        addBody("Xem lại và đánh dấu đầy đủ từ vựng để hoàn thành bài ôn.");
        TextView begin = button("Bắt đầu ôn  →");
        begin.setOnClickListener(v -> showPage(2));
        column.addView(begin);
    }

    private void renderVocabulary() {
        addTitle("Ôn từ vựng");
        vocabulary = array(attempt, "vocabulary");
        addBody("Đánh dấu từng từ sau khi ôn lại.");
        for (JsonElement value : vocabulary) {
            if (!value.isJsonObject()) continue;
            JsonObject item = value.getAsJsonObject();
            String id = string(item, "item_id");
            LinearLayout word = card();
            word.addView(text(value(item, "headword", "Từ vựng"), 17, 0xfff7f8ff, true));
            word.addView(text(value(item, "description_vi", value(item, "explanation_en", "")),
                14, 0xffc4cde8, false));
            word.addView(text(value(item, "example", ""), 13, 0xffb8c4e1, false));
            TextView seen = button(seenVocabulary.contains(id) ? "Đã ôn ✓" : "Đánh dấu đã ôn");
            seen.setEnabled(!seenVocabulary.contains(id));
            seen.setOnClickListener(v -> markSeen(id, seen));
            word.addView(seen);
            column.addView(word);
        }
        TextView next = button("Hoàn thành ôn tập  →");
        next.setEnabled(seenVocabulary.size() == vocabulary.size() && !vocabulary.isEmpty());
        next.setOnClickListener(v -> submitReview(next));
        column.addView(next);
        status = addBody("");
    }

    private void markSeen(String itemId, TextView control) {
        String attemptId = reviewAttemptId;
        control.setEnabled(false);
        JsonObject answer = new JsonObject(); answer.addProperty("seen", true);
        AuthRepository.get(this).saveReviewDraft(reviewAttemptId, "vocabulary", itemId, answer,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    if (!attemptId.equals(reviewAttemptId) || isFinishing()) return;
                    seenVocabulary.add(itemId);
                    if (page != 2 || !control.isAttachedToWindow()) return;
                    control.setText("Đã ôn ✓");
                    control.setEnabled(false);
                    status.setText("Đã lưu tiến độ từ vựng.");
                    if (seenVocabulary.size() == vocabulary.size()) {
                        View next = column.getChildAt(column.getChildCount() - 2);
                        if (next != null) next.setEnabled(true);
                    }
                }
                @Override public void failure(String code, String message) {
                    if (!attemptId.equals(reviewAttemptId) || isFinishing()
                            || page != 2 || !control.isAttachedToWindow()) return;
                    control.setEnabled(true);
                    status.setText(message == null ? "Không lưu được tiến độ." : message);
                }
            });
    }

    private void submitReview(TextView control) {
        if (submitting || reviewAttemptId == null || vocabulary.isEmpty()
                || seenVocabulary.size() != vocabulary.size()) return;
        String attemptId = reviewAttemptId;
        JsonArray reviewed = new JsonArray();
        for (JsonElement element : vocabulary) {
            JsonObject answer = new JsonObject();
            answer.addProperty("item_id", string(element.getAsJsonObject(), "item_id"));
            answer.addProperty("seen", true);
            reviewed.add(answer);
        }
        LearningAttemptStore store = new LearningAttemptStore(this);
        String key = store.getOrCreateSubmissionKey(attemptId, "review-vocabulary");
        submitting = true;
        control.setEnabled(false);
        status.setText("Đang nộp bài ôn…");
        AuthRepository.get(this).submitReview(attemptId, key, reviewed,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    store.clearSubmissionKey(attemptId, "review-vocabulary");
                    submitting = false;
                    if (isFinishing() || page != 2 || !attemptId.equals(reviewAttemptId)) return;
                    submissionResult = response;
                    showPage(5);
                }
                @Override public void failure(String code, String message) {
                    submitting = false;
                    if (isFinishing() || page != 2 || !attemptId.equals(reviewAttemptId)) return;
                    control.setEnabled(true);
                    status.setText(message == null ? "Không nộp được bài ôn. Vui lòng thử lại." : message);
                }
            });
    }

    private void renderResult() {
        addTitle("Kết quả ôn tập");
        if (submissionResult == null) {
            addBody("Chưa có xác nhận kết quả từ máy chủ.");
            return;
        }
        if (submissionResult.has("vocabulary_reviewed")) {
            addBody("Đã ôn " + value(submissionResult, "vocabulary_reviewed", "0") + " từ vựng.");
        } else {
            addBody("Đã hoàn thành bài ôn.");
        }
        addBody("Điểm mốc được cộng: " + value(submissionResult, "points_awarded", "0"));
        TextView back = button("Về lịch ôn  →");
        back.setOnClickListener(v -> { submissionResult = null; reviewAttemptId = null; showPage(0); });
        column.addView(back);
    }

    private void loadReviewHistory() {
        showPage(6);
    }

    private void renderReviewHistory() {
        addTitle("Lịch sử ôn tập");
        status = addBody("Đang tải lịch sử ôn…");
        AuthRepository.get(this).reviewHistory(0, 50, new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                if (isFinishing() || page != 6) return;
                column.removeView(status);
                JsonArray items = array(response, "items");
                if (items.isEmpty()) addBody("Chưa có lượt ôn nào.");
                for (JsonElement element : items) {
                    JsonObject item = element.getAsJsonObject();
                    addBody(value(item, "lesson_title", "Bài học") + " · "
                        + statusLabel(value(item, "status", "")) + " · " + value(item, "started_at", ""));
                }
            }
            @Override public void failure(String code, String message) {
                if (!isFinishing() && status != null) status.setText(message);
            }
        });
    }

    private void restoreSeenDrafts() {
        seenVocabulary.clear();
        JsonArray drafts = array(attempt, "drafts");
        for (JsonElement element : drafts) if (element.isJsonObject()) {
            JsonObject draft = element.getAsJsonObject();
            if ("vocabulary".equals(string(draft, "item_kind"))
                && bool(object(draft, "answer"), "seen")) seenVocabulary.add(string(draft, "item_id"));
        }
    }

    private void addTitle(String value) { column.addView(text(value, 23, 0xfff8c957, true)); }
    private TextView addBody(String value) {
        TextView view = text(value == null ? "" : value, 14, 0xffc4cde8, false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.topMargin = dp(10);
        column.addView(view, params); return view;
    }
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12)); card.setBackgroundResource(R.drawable.state_card);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.topMargin = dp(10);
        card.setLayoutParams(params); return card;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(value == null ? "" : value);
        view.setTextSize(size); view.setTextColor(color); if (bold) view.setTypeface(null, android.graphics.Typeface.BOLD); return view;
    }
    private TextView button(String value) {
        TextView view = text(value, 15, 0xff171a36, true); view.setGravity(android.view.Gravity.CENTER);
        view.setPadding(dp(12), dp(12), dp(12), dp(12)); view.setBackgroundResource(R.drawable.state_button);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(52)); params.topMargin = dp(12);
        view.setLayoutParams(params);
        return view;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private JsonObject object(JsonObject source, String key) {
        JsonElement value = source == null ? null : source.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }
    private JsonArray array(JsonObject source, String key) {
        JsonElement value = source == null ? null : source.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }
    private String string(JsonObject source, String key) {
        JsonElement value = source == null ? null : source.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }
    private String value(JsonObject source, String key, String fallback) {
        String value = string(source, key); return value == null || value.isEmpty() ? fallback : value;
    }
    private boolean bool(JsonObject source, String key) {
        try { return source != null && source.has(key) && source.get(key).getAsBoolean(); }
        catch (Exception ignored) { return false; }
    }
    private String statusLabel(String value) {
        switch (value == null ? "" : value) {
            case "due_today": return "Đến hạn hôm nay";
            case "upcoming": return "Sắp đến hạn";
            case "completed": return "Đã hoàn thành";
            case "expired": return "Đã hết hạn";
            case "revoked": return "Nội dung đã bị thu hồi";
            default: return "Trạng thái chưa rõ";
        }
    }
    private int statusColor(String state) { return "due_today".equals(state) ? 0xfff8c957 : 0xff77e5c2; }

    private void navigateBack() {
        if (page == 6) { showPage(0); return; }
        if (submitting) return;
        if (page > 0 && page < 5) showPage(page == 1 ? 0 : 1);
        else if (page == 5) { submissionResult = null; showPage(0); }
        else finish();
    }
}

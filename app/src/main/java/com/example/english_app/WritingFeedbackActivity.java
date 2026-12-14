package com.example.english_app;

import android.content.Intent;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.example.english_app.api.AuthRepository;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class WritingFeedbackActivity extends LearningBaseActivity {
    public static final String EXTRA_SUBMISSION_JSON = "writing_submission_json";
    private static final String EXTRA_RESULT_PROMPT = "revision_result_prompt";
    private static final String EXTRA_RESULT_ORIGINAL = "revision_result_original";
    private static final String EXTRA_RESULT_TEXT = "revision_result_text";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String attemptId;
    private String resultPrompt;
    private TextView subtitle;
    private LinearLayout column;
    private ScrollView scroll;
    private boolean loading;
    private final Set<String> retriesInFlight = new HashSet<>();
    private JsonArray submittedAnswers = new JsonArray();
    private final Runnable poll = this::loadFeedback;

    static Intent revisionResult(Context context, String attemptId, String promptId,
                                 String original, String revision) {
        return new Intent(context, WritingFeedbackActivity.class)
            .putExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID, attemptId)
            .putExtra(EXTRA_RESULT_PROMPT, promptId)
            .putExtra(EXTRA_RESULT_ORIGINAL, original)
            .putExtra(EXTRA_RESULT_TEXT, revision);
    }

    @Override protected int layout() {
        return getIntent().hasExtra(EXTRA_RESULT_PROMPT)
            ? R.layout.activity_writing_revision_result : R.layout.activity_writing_feedback;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
        resultPrompt = getIntent().getStringExtra(EXTRA_RESULT_PROMPT);
        column = findViewById(R.id.contentColumn);
        scroll = findViewById(R.id.rootScroll);
        subtitle = findViewById(R.id.subtitle);
        hideSampleCards();
        if (resultPrompt == null) {
            ((TextView) findViewById(R.id.eyebrow)).setText("NHẬN XÉT BÀI VIẾT");
            findViewById(R.id.revise).setVisibility(View.GONE);
            loadSubmittedAnswers();
            showSubmittedAnswersWhileLoading();
        } else {
            showRevisionPreview();
        }
        findViewById(R.id.history).setOnClickListener(v -> {
            if (resultPrompt != null) {
                finish();
                return;
            }
            Intent intent = new Intent(this, ProgressRankingActivity.class);
            intent.putExtra(ProgressRankingActivity.EXTRA_SCREEN, ProgressRankingActivity.SCREEN_HISTORY);
            startActivity(intent);
        });
        if (attemptId == null) {
            subtitle.setText(submittedAnswers.isEmpty()
                ? "Mở nhận xét từ màn hình hoàn thành bài học để xem dữ liệu của bạn."
                : "Đang tải nhận xét cho bài viết đã nộp.");
            return;
        }
        loadFeedback();
    }

    private void loadFeedback() {
        if (attemptId == null || loading || isFinishing()) return;
        loading = true;
        AuthRepository.get(this).writingFeedback(attemptId, new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                loading = false;
                if (isFinishing()) return;
                render(response);
            }
            @Override public void failure(String code, String message) {
                loading = false;
                if (!isFinishing()) subtitle.setText(message == null ? "Không tải được nhận xét." : message);
            }
        });
    }

    private void render(JsonObject response) {
        List<WritingFeedbackMapper.Entry> entries = WritingFeedbackMapper.map(response);
        if (resultPrompt != null) {
            renderRevisionResult(entries);
            return;
        }
        entries.sort(Comparator.comparingInt(entry -> entry.version));
        boolean originalPending = false;
        boolean revisionPending = false;
        int readyOriginals = 0;
        boolean hasDeferredQuota = false;
        Set<String> shownRetryJobs = new HashSet<>();
        Map<String, LinearLayout> promptCards = new LinkedHashMap<>();
        JsonArray versions = array(response, "writing_versions");
        int previousScroll = scroll.getScrollY();
        hideSampleCards();
        removeDynamicCards();
        handler.removeCallbacks(poll);
        View revise = findViewById(R.id.revise);
        if (revise != null) revise.setVisibility(View.GONE);
        int insertAt = column.indexOfChild(findViewById(R.id.history));
        if (insertAt < 0) insertAt = column.getChildCount();

        for (WritingFeedbackMapper.Entry entry : entries) {
            // Show only the latest submitted version for each prompt. As soon as a
            // correction exists, its text/status replace the original in this card.
            if (entry.version == 1 && hasVersion(versions, entry.promptId, 2)) continue;
            LinearLayout answerCard = promptCards.get(entry.promptId);
            if (answerCard == null) {
                answerCard = card();
                int number = promptCards.size() + 1;
                answerCard.addView(text("Câu " + number, 15, 0xfff8c957, true));
                promptCards.put(entry.promptId, answerCard);
                column.addView(answerCard, insertAt++);
            }
            if (entry.version > 1) {
                int number = promptNumber(promptCards, entry.promptId);
                answerCard.addView(text("Câu trả lời hiện tại: " + entry.text,
                    14, 0xfff7f8ff, false));
                String correctionStatus = stateLabel(entry.status, entry.retryAfterAt);
                if ("ready".equals(entry.status)) correctionStatus = "Đã có nhận xét cho bản sửa";
                else if (isPending(entry.status)) correctionStatus = "Đã gửi bản sửa · " + correctionStatus;
                answerCard.addView(text(correctionStatus,
                    13, "ready".equals(entry.status) ? 0xff77e5c2 : 0xffc4cde8, false));
                if (hasCompleteFeedback(entry.feedback)) {
                    appendFeedback(answerCard, entry.feedback);
                    if ("ready".equals(entry.status)) readyOriginals++;
                } else if ("missing_feedback".equals(entry.status)) {
                    answerCard.addView(text("Dữ liệu nhận xét bản sửa trả về chưa đầy đủ.",
                        13, 0xffc4cde8, false));
                }
                if (entry.canRetry && shownRetryJobs.add(entry.jobId)) {
                    boolean retrying = retriesInFlight.contains(entry.jobId);
                    TextView retryButton = text(retrying ? "Đang gửi yêu cầu thử lại…" : "Thử tạo nhận xét lại",
                        14, 0xff77e5c2, true);
                    retryButton.setEnabled(!retrying);
                    retryButton.setOnClickListener(v -> retry(entry.jobId, retryButton));
                    answerCard.addView(retryButton);
                }
                TextView resultLink = text("Xem câu gốc và bản sửa " + number + "  →", 14, 0xff77e5c2, true);
                resultLink.setOnClickListener(v -> startActivity(revisionResult(
                    this, attemptId, entry.promptId, null, entry.text)));
                answerCard.addView(resultLink);
                revisionPending |= isPending(entry.status);
                hasDeferredQuota |= "deferred_quota".equals(entry.status);
                continue;
            }
            answerCard.addView(text("Câu gốc: " + entry.text, 14, 0xfff7f8ff, false));
            answerCard.addView(text(stateLabel(entry.status, entry.retryAfterAt), 13,
                "ready".equals(entry.status) ? 0xff77e5c2 : 0xffc4cde8, false));
            if (hasCompleteFeedback(entry.feedback)) {
                appendFeedback(answerCard, entry.feedback);
            } else if ("missing_feedback".equals(entry.status)) {
                answerCard.addView(text("Dữ liệu nhận xét trả về chưa đầy đủ.",
                    13, 0xffc4cde8, false));
            }
            if ("ready".equals(entry.status) && hasCompleteFeedback(entry.feedback)) readyOriginals++;
            originalPending |= isPending(entry.status);
            hasDeferredQuota |= "deferred_quota".equals(entry.status);
            if (entry.canRetry && shownRetryJobs.add(entry.jobId)) {
                boolean retrying = retriesInFlight.contains(entry.jobId);
                TextView button = text(retrying ? "Đang gửi yêu cầu thử lại…" : "Thử tạo nhận xét lại",
                    14, 0xff77e5c2, true);
                button.setEnabled(!retrying);
                button.setOnClickListener(v -> retry(entry.jobId, button));
                answerCard.addView(button);
            }

        }

        if (entries.isEmpty() && !submittedAnswers.isEmpty()) {
            showOriginalAnswers(submittedAnswers, insertAt,
                "Máy chủ chưa trả trạng thái nhận xét cho câu này.");
            subtitle.setText("Đã lưu bài viết. Chưa có trạng thái nhận xét.");
        } else if (entries.isEmpty()) {
            subtitle.setText("Chưa tải được các câu đã nộp.");
        } else {
            String summary = "Đã nhận xét " + readyOriginals + "/" + promptCards.size() + " câu";
            if (originalPending) summary += " · Câu gốc đang chờ";
            if (revisionPending) summary += " · Bản sửa đang chờ";
            subtitle.setText(summary);
        }

        if (originalPending || revisionPending) {
            handler.postDelayed(poll, nextPollDelay(entries, hasDeferredQuota));
        }
        scroll.post(() -> scroll.scrollTo(0, previousScroll));
    }

    private boolean hasCompleteFeedback(JsonObject feedback) {
        return feedback != null
            && !value(feedback, "grammar_feedback", "").trim().isEmpty()
            && !value(feedback, "usage_feedback", "").trim().isEmpty()
            && !value(feedback, "naturalness_feedback", "").trim().isEmpty()
            && !value(feedback, "suggested_sentence", "").trim().isEmpty();
    }

    private int promptNumber(Map<String, LinearLayout> cards, String promptId) {
        int number = 1;
        for (String id : cards.keySet()) {
            if (id.equals(promptId)) return number;
            number++;
        }
        return number;
    }

    private void showRevisionPreview() {
        showRevisionCard(getIntent().getStringExtra(EXTRA_RESULT_ORIGINAL),
            getIntent().getStringExtra(EXTRA_RESULT_TEXT));
    }

    private LinearLayout showRevisionCard(String original, String revision) {
        removeDynamicCards();
        LinearLayout result = card();
        if (original != null && !original.isEmpty()) {
            result.addView(text("Câu gốc", 14, 0xfff8c957, true));
            result.addView(text(original, 14, 0xfff7f8ff, false));
        }
        if (revision != null && !revision.isEmpty()) {
            result.addView(text("Bản sửa", 14, 0xfff8c957, true));
            result.addView(text(revision, 14, 0xfff7f8ff, false));
        }
        column.addView(result, column.indexOfChild(findViewById(R.id.history)));
        return result;
    }

    private void renderRevisionResult(List<WritingFeedbackMapper.Entry> entries) {
        handler.removeCallbacks(poll);
        String original = getIntent().getStringExtra(EXTRA_RESULT_ORIGINAL);
        WritingFeedbackMapper.Entry revision = null;
        for (WritingFeedbackMapper.Entry entry : entries) {
            if (!resultPrompt.equals(entry.promptId)) continue;
            if (entry.version == 1) original = entry.text;
            if (entry.version > 1 && (revision == null || entry.version > revision.version)) {
                revision = entry;
            }
        }
        if (revision == null) {
            showRevisionCard(original, getIntent().getStringExtra(EXTRA_RESULT_TEXT));
            subtitle.setText("Đang chờ máy chủ cập nhật bản sửa…");
            handler.postDelayed(poll, 8000L);
            return;
        }

        LinearLayout result = showRevisionCard(original, revision.text);
        subtitle.setText(stateLabel(revision.status, revision.retryAfterAt));
        if (hasCompleteFeedback(revision.feedback)) appendFeedback(result, revision.feedback);
        else if ("missing_feedback".equals(revision.status)) {
            result.addView(text("Nhận xét bản sửa chưa đầy đủ.", 13, 0xffc4cde8, false));
        }
        if (revision.canRetry) {
            String jobId = revision.jobId;
            TextView button = text("Thử tạo nhận xét lại", 14, 0xff77e5c2, true);
            button.setEnabled(!retriesInFlight.contains(jobId));
            button.setOnClickListener(v -> retry(jobId, button));
            result.addView(button);
        }
        if (isPending(revision.status)) {
            handler.postDelayed(poll, nextPollDelay(java.util.Collections.singletonList(revision),
                "deferred_quota".equals(revision.status)));
        }
    }

    private void appendFeedback(LinearLayout card, JsonObject feedback) {
        appendFeedbackField(card, "Ngữ pháp", value(feedback, "grammar_feedback", ""));
        appendFeedbackField(card, "Cách dùng từ", value(feedback, "usage_feedback", ""));
        appendFeedbackField(card, "Độ tự nhiên", value(feedback, "naturalness_feedback", ""));
        JsonArray missing = array(feedback, "missing_target");
        StringBuilder missingText = new StringBuilder();
        for (JsonElement item : missing) {
            if (item == null || item.isJsonNull()) continue;
            if (missingText.length() > 0) missingText.append(", ");
            missingText.append(item.isJsonPrimitive() ? item.getAsString() : item.toString());
        }
        card.addView(text(missingText.length() == 0 ? "Mục tiêu còn thiếu: Không có"
            : "Mục tiêu còn thiếu: " + missingText, 13, 0xffc4cde8, false));
        String suggestion = value(feedback, "suggested_sentence", "");
        if (!suggestion.isEmpty()) card.addView(text("Gợi ý: " + suggestion, 13, 0xff77e5c2, false));
    }

    private void appendFeedbackField(LinearLayout card, String label, String value) {
        card.addView(text(label, 13, 0xfff8c957, true));
        card.addView(text(value.isEmpty() ? "Chưa có nhận xét cho phần này." : value,
            13, 0xffc4cde8, false));
    }

    private void loadSubmittedAnswers() {
        String raw = getIntent().getStringExtra(EXTRA_SUBMISSION_JSON);
        if (raw == null || raw.trim().isEmpty()) return;
        try {
            JsonElement parsed = com.google.gson.JsonParser.parseString(raw);
            if (parsed.isJsonObject()) submittedAnswers = array(parsed.getAsJsonObject(), "answers");
        } catch (Exception ignored) { submittedAnswers = new JsonArray(); }
    }

    private void showSubmittedAnswersWhileLoading() {
        showOriginalAnswers(submittedAnswers);
    }

    private void showOriginalAnswers(JsonArray answers) {
        int insertAt = column.indexOfChild(findViewById(R.id.history));
        if (insertAt < 0) insertAt = column.getChildCount();
        showOriginalAnswers(answers, insertAt, "Đang tải nhận xét cho câu này…");
    }

    private void showOriginalAnswers(JsonArray answers, int insertAt, String stateText) {
        int index = 0;
        for (JsonElement element : answers) {
            if (!element.isJsonObject()) continue;
            JsonObject answer = element.getAsJsonObject();
            String original = value(answer, "text", "");
            if (original.isEmpty()) continue;
            index++;
            LinearLayout card = card();
            card.addView(text("Câu đã nộp · " + index, 15, 0xfff8c957, true));
            card.addView(text("Câu gốc: " + original, 14, 0xfff7f8ff, false));
            card.addView(text(stateText, 13, 0xffc4cde8, false));
            column.addView(card, insertAt++);
        }
    }

    private boolean isPending(String state) {
        return "queued".equals(state) || "processing".equals(state)
            || "retryable_error".equals(state) || "deferred_quota".equals(state);
    }

    private long nextPollDelay(List<WritingFeedbackMapper.Entry> entries, boolean hasDeferredQuota) {
        for (WritingFeedbackMapper.Entry entry : entries) {
            if ("queued".equals(entry.status) || "processing".equals(entry.status)
                    || "retryable_error".equals(entry.status)) return 8000L;
        }
        if (!hasDeferredQuota) return 8000L;
        long earliest = Long.MAX_VALUE;
        for (WritingFeedbackMapper.Entry entry : entries) {
            if (!"deferred_quota".equals(entry.status)) continue;
            if (entry.retryAfterAt.isEmpty()) return 30000L;
            try {
                long remaining = java.time.Instant.parse(entry.retryAfterAt).toEpochMilli()
                    - System.currentTimeMillis();
                earliest = Math.min(earliest, Math.max(5000L, remaining));
            } catch (java.time.format.DateTimeParseException invalidTimestamp) {
                return 30000L;
            }
        }
        return earliest == Long.MAX_VALUE ? 30000L : earliest;
    }

    private boolean hasVersion(JsonArray versions, String promptId, int version) {
        for (JsonElement element : versions) if (element.isJsonObject()) {
            JsonObject writing = element.getAsJsonObject();
            if (promptId.equals(value(writing, "prompt_id", ""))
                    && number(writing, "version") == version) return true;
        }
        return false;
    }

    private void retry(String id, TextView retryButton) {
        if (id.isEmpty() || !retriesInFlight.add(id)) return;
        retryButton.setEnabled(false);
        retryButton.setText("Đang gửi yêu cầu thử lại…");
        AuthRepository.get(this).retryWritingFeedback(attemptId, id,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    retriesInFlight.remove(id);
                    loadFeedback();
                }
                @Override public void failure(String code, String message) {
                    retriesInFlight.remove(id);
                    if (isFinishing()) return;
                    retryButton.setEnabled(true);
                    retryButton.setText(message == null ? "Không thử lại được. Chạm để thử lại." : message);
                }
            });
    }

    private void hideSampleCards() {
        for (int id : new int[]{R.id.original, R.id.grammar, R.id.usage, R.id.natural}) {
            View view = findViewById(id); if (view != null) view.setVisibility(View.GONE);
        }
    }
    private void removeDynamicCards() {
        for (int i = column.getChildCount() - 1; i >= 0; i--) {
            Object tag = column.getChildAt(i).getTag();
            if ("feedback_job".equals(tag)) column.removeViewAt(i);
        }
    }
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this); card.setTag("feedback_job");
        card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackgroundResource(R.drawable.lv_panel);
        return card;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color);
        if (bold) view.setTypeface(null, android.graphics.Typeface.BOLD); view.setPadding(0, dp(6), 0, dp(6)); return view;
    }
    private String stateLabel(String state, String retryAfterAt) {
        switch (state == null ? "" : state) {
            case "queued": return "Đang chờ nhận xét";
            case "processing": return "Đang tạo nhận xét";
            case "retryable_error": return "Tạm lỗi · máy chủ sẽ tự thử lại";
            case "deferred_quota": return retryAfterAt == null || retryAfterAt.isEmpty()
                ? "Đang chờ lượt nhận xét tiếp theo"
                : "Đang chờ lượt tiếp theo · " + retryAfterAt;
            case "ready": return "Đã có nhận xét";
            case "failed": return "Không thể tạo nhận xét · có thể thử lại";
            case "missing_feedback": return "Chưa có nhận xét cho câu này";
            default: return state == null || state.isEmpty() ? "Chưa có nhận xét cho câu này" : state;
        }
    }

    private JsonArray array(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }
    private String value(JsonObject object, String key, String fallback) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || value.isJsonNull() || value.getAsString().isEmpty() ? fallback : value.getAsString();
    }
    private int number(JsonObject object, String key) {
        try { return object != null && object.has(key) ? object.get(key).getAsInt() : 0; }
        catch (Exception ignored) { return 0; }
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override protected void onResume() { super.onResume(); if (attemptId != null) loadFeedback(); }
    @Override protected void onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy(); }
}

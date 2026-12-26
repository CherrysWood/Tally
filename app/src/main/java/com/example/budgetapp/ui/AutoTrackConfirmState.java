package com.example.budgetapp.ui;

/**
 * 保存自动记账确认弹窗在“最小化到底部边缘”与“再次呼出”之间的草稿状态。
 */
public class AutoTrackConfirmState {
    public boolean active = false;
    public String amountText = "";
    public int type = 0; // 0支出, 1收入, 2转账, 3负债, 4借出
    public String category = "";
    public String subCategory = null;
    public String customCategory = "";
    public String note = "";
    public String remark = "";
    public String targetObject = "";
    public int matchedAssetId = 0;
    public int selectedAssetId = -1; // -1 表示尚未手动选择，使用 matched/default
    public int transferTargetAssetId = 0;
    public String transferFeeText = "";
    public final java.util.List<String> selectedTags = new java.util.ArrayList<>();
    public String currencySymbol = "¥";
    public String photoPath = null;
    public long transactionTime = 0L;
    public boolean excludeFromBudget = false;

    private static AutoTrackConfirmState instance;

    public static synchronized AutoTrackConfirmState getInstance() {
        if (instance == null) {
            instance = new AutoTrackConfirmState();
        }
        return instance;
    }

    public synchronized void reset(double amount, int type, String category, String note,
                                   int matchedAssetId, String initialSymbol, long transactionTime) {
        reset(amount, type, category, null, note, matchedAssetId, 0, initialSymbol, transactionTime);
    }

    public synchronized void reset(double amount, int type, String category, String subCategory,
                                   String note, int matchedAssetId, int transferTargetAssetId,
                                   String initialSymbol, long transactionTime) {
        reset(amount, type, category, subCategory, note, matchedAssetId,
                transferTargetAssetId, initialSymbol, transactionTime, "");
    }

    public synchronized void reset(double amount, int type, String category, String subCategory,
                                   String note, int matchedAssetId, int transferTargetAssetId,
                                   String initialSymbol, long transactionTime, String initialTag) {
        this.active = true;
        this.amountText = String.valueOf(amount);
        this.type = type;
        this.category = category != null ? category : "";
        this.subCategory = subCategory;
        this.customCategory = "";
        this.note = note != null ? note : "";
        this.remark = com.example.budgetapp.util.ThemeConfig.extractEditableRemark(note, "");
        this.targetObject = "";
        this.matchedAssetId = matchedAssetId;
        this.selectedAssetId = -1;
        this.transferTargetAssetId = Math.max(0, transferTargetAssetId);
        this.transferFeeText = "";
        this.selectedTags.clear();
        String normTag = com.example.budgetapp.util.TagManager.normalizeTag(initialTag);
        if (!normTag.isEmpty()) {
            this.selectedTags.add(normTag);
        }
        this.currencySymbol = initialSymbol != null ? initialSymbol : "¥";
        this.photoPath = null;
        this.transactionTime = transactionTime;
        this.excludeFromBudget = false;
    }

    public synchronized void clear() {
        this.active = false;
        this.photoPath = null;
        this.subCategory = null;
        this.selectedAssetId = -1;
        this.transferTargetAssetId = 0;
        this.transferFeeText = "";
        this.selectedTags.clear();
    }
}

import '../../domain/entities/dsa_topic.dart';

/// State for the DSA Tracker feature.
class DsaState {
  final List<DsaTopic> topics;
  final bool isLoading;
  final bool isSyncing;
  final String? error;
  final DsaCategory? selectedCategory; // null = show all
  final DsaDifficulty? selectedDifficulty; // null = show all
  final bool showOnlyDueRevisions;
  final Map<String, dynamic>? lastSyncStats;

  const DsaState({
    this.topics = const [],
    this.isLoading = false,
    this.isSyncing = false,
    this.error,
    this.selectedCategory,
    this.selectedDifficulty,
    this.showOnlyDueRevisions = false,
    this.lastSyncStats,
  });

  /// Filtered list based on selected category + difficulty + revision filter
  List<DsaTopic> get filtered {
    return topics.where((t) {
      if (showOnlyDueRevisions && !t.needsRevision) return false;
      final matchCat =
          selectedCategory == null || t.category == selectedCategory;
      final matchDiff =
          selectedDifficulty == null || t.difficulty == selectedDifficulty;
      return matchCat && matchDiff;
    }).toList();
  }

  int get totalCount => topics.length;
  int get solvedCount => topics.where((t) => t.isSolved).length;
  int get pendingCount => topics.where((t) => !t.isSolved).length;
  int get dueRevisionsCount => topics.where((t) => t.needsRevision).length;

  // ── Date helpers (used by the home dashboard) ───────────────────────────

  /// Formats a date as "yyyy-MM-dd", the same shape as DsaTopic.solvedDate.
  static String dayKey(DateTime d) =>
      '${d.year}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

  /// All days ("yyyy-MM-dd") on which at least one problem was solved.
  /// Uses only the first 10 characters, so it also works if the backend
  /// sends a full timestamp like "2026-11-11T09:30:00".
  Set<String> get solvedDays {
    return topics
        .where(
          (t) =>
              t.isSolved && t.solvedDate != null && t.solvedDate!.length >= 10,
        )
        .map((t) => t.solvedDate!.substring(0, 10))
        .toSet();
  }

  /// Problems solved today.
  int get solvedTodayCount {
    final today = dayKey(DateTime.now());
    return topics
        .where(
          (t) =>
              t.isSolved &&
              t.solvedDate != null &&
              t.solvedDate!.startsWith(today),
        )
        .length;
  }

  /// Problems solved in the last [days] days, including today.
  int solvedInLastDays(int days) {
    final now = DateTime.now();
    final keys = <String>{
      for (var i = 0; i < days; i++)
        dayKey(DateTime(now.year, now.month, now.day - i)),
    };
    return topics
        .where(
          (t) =>
              t.isSolved &&
              t.solvedDate != null &&
              t.solvedDate!.length >= 10 &&
              keys.contains(t.solvedDate!.substring(0, 10)),
        )
        .length;
  }

  /// Streak: consecutive days (ending today, or yesterday if nothing has been
  /// solved yet today) with at least one problem solved.
  /// Returns 0 once a full day has been missed.
  int get streak {
    final days = solvedDays;
    if (days.isEmpty) return 0;

    final now = DateTime.now();
    var cursor = DateTime(now.year, now.month, now.day);

    // Nothing solved today yet? The streak is still alive until midnight,
    // so start counting from yesterday.
    if (!days.contains(dayKey(cursor))) {
      cursor = DateTime(cursor.year, cursor.month, cursor.day - 1);
    }

    var count = 0;
    while (days.contains(dayKey(cursor))) {
      count++;
      cursor = DateTime(cursor.year, cursor.month, cursor.day - 1);
    }
    return count;
  }

  /// The category that needs the most practice: lowest solved ratio among
  /// categories that still have unsolved problems. Ties go to the category
  /// with more problems. "Other" is ignored. Null when there is nothing to
  /// practise (no topics, or everything is solved).
  ({DsaCategory category, int solved, int total})? get weakestCategory {
    final totals = <DsaCategory, int>{};
    final solved = <DsaCategory, int>{};

    for (final t in topics) {
      if (t.category == DsaCategory.other) continue;
      totals[t.category] = (totals[t.category] ?? 0) + 1;
      if (t.isSolved) {
        solved[t.category] = (solved[t.category] ?? 0) + 1;
      }
    }

    final candidates = totals.entries
        .where((e) => (solved[e.key] ?? 0) < e.value)
        .toList();
    if (candidates.isEmpty) return null;

    candidates.sort((a, b) {
      final ratioA = (solved[a.key] ?? 0) / a.value;
      final ratioB = (solved[b.key] ?? 0) / b.value;
      final byRatio = ratioA.compareTo(ratioB);
      if (byRatio != 0) return byRatio;
      return b.value.compareTo(a.value);
    });

    final best = candidates.first;
    return (
      category: best.key,
      solved: solved[best.key] ?? 0,
      total: best.value,
    );
  }

  DsaState copyWith({
    List<DsaTopic>? topics,
    bool? isLoading,
    bool? isSyncing,
    String? error,
    DsaCategory? selectedCategory,
    DsaDifficulty? selectedDifficulty,
    bool? showOnlyDueRevisions,
    Map<String, dynamic>? lastSyncStats,
    bool clearCategory = false,
    bool clearDifficulty = false,
    bool clearError = false,
    bool clearSyncStats = false,
  }) {
    return DsaState(
      topics: topics ?? this.topics,
      isLoading: isLoading ?? this.isLoading,
      isSyncing: isSyncing ?? this.isSyncing,
      error: clearError ? null : (error ?? this.error),
      selectedCategory: clearCategory
          ? null
          : (selectedCategory ?? this.selectedCategory),
      selectedDifficulty: clearDifficulty
          ? null
          : (selectedDifficulty ?? this.selectedDifficulty),
      showOnlyDueRevisions: showOnlyDueRevisions ?? this.showOnlyDueRevisions,
      lastSyncStats: clearSyncStats
          ? null
          : (lastSyncStats ?? this.lastSyncStats),
    );
  }
}

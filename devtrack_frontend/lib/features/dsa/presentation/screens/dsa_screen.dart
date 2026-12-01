import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/theme/app_theme.dart';
import '../../domain/entities/dsa_topic.dart';
import '../notifiers/dsa_notifier.dart';
import '../providers/dsa_state.dart';
import '../widgets/dsa_analytics_chart.dart';

class DsaScreen extends ConsumerStatefulWidget {
  const DsaScreen({super.key});

  @override
  ConsumerState<DsaScreen> createState() => _DsaScreenState();
}

class _DsaScreenState extends ConsumerState<DsaScreen> {
  final _searchController = TextEditingController();
  String _query = '';

  @override
  void initState() {
    super.initState();
    Future.microtask(
      () => ref.read(dsaNotifierProvider.notifier).fetchAll(silent: true),
    );
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  Color _diffColor(DsaDifficulty d) {
    switch (d) {
      case DsaDifficulty.easy:
        return AppColors.statusGreen;
      case DsaDifficulty.medium:
        return AppColors.statusAmber;
      case DsaDifficulty.hard:
        return AppColors.statusRed;
    }
  }

  void _showSyncSheet(BuildContext context) {
    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
      ),
      builder: (sheetContext) => _SyncProfileBottomSheet(parentRef: ref),
    );
  }

  Future<bool> _confirmDelete(String name) async {
    final confirm = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('Delete Topic'),
        content: Text('Remove "$name"?'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, false),
            child: const Text('Cancel'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('Delete', style: TextStyle(color: Colors.red)),
          ),
        ],
      ),
    );
    return confirm == true;
  }

  void _setQuery(String value) => setState(() => _query = value);

  void _clearQuery() {
    _searchController.clear();
    setState(() => _query = '');
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(dsaNotifierProvider);
    final notifier = ref.read(dsaNotifierProvider.notifier);

    // Show an error once when it appears, not on every rebuild.
    ref.listen(dsaNotifierProvider, (previous, next) {
      final err = next.error;
      if (err != null && err != previous?.error) {
        ScaffoldMessenger.of(context)
          ..hideCurrentSnackBar()
          ..showSnackBar(
            SnackBar(content: Text(err), backgroundColor: Colors.red),
          );
      }
    });

    // Search runs locally on top of the notifier's filtered list.
    final q = _query.trim().toLowerCase();
    final topics = q.isEmpty
        ? state.filtered
        : state.filtered
              .where((t) => t.topicName.toLowerCase().contains(q))
              .toList();

    return Scaffold(
      appBar: AppBar(
        // DSA is a bottom-tab screen, so no back arrow.
        automaticallyImplyLeading: false,
        title: const Text('DSA Tracker'),
        actions: [
          IconButton(
            icon: const Icon(Icons.sync_rounded),
            tooltip: 'Sync LeetCode / Codeforces',
            onPressed: () => _showSyncSheet(context),
          ),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: () async {
          await notifier.fetchAll(silent: true, showErrors: true);
        },
        child: CustomScrollView(
          physics: const AlwaysScrollableScrollPhysics(),
          slivers: [
            // ── Stats, due alert, analytics (scroll away) ─────────────
            SliverToBoxAdapter(
              child: Column(
                children: [
                  if (state.isSyncing)
                    const LinearProgressIndicator(minHeight: 2),
                  _StatsBanner(state: state),
                  if (state.dueRevisionsCount > 0)
                    _SpacedRepetitionAlertBanner(
                      dueCount: state.dueRevisionsCount,
                      isFiltered: state.showOnlyDueRevisions,
                      onToggleFilter: notifier.toggleDueRevisionsFilter,
                    ),
                  DsaAnalyticsChart(state: state),
                ],
              ),
            ),

            // ── Search + filters (stay pinned while the list scrolls) ──
            SliverPersistentHeader(
              pinned: true,
              delegate: _PinnedHeaderDelegate(
                height: 134,
                background: Theme.of(context).scaffoldBackgroundColor,
                child: _FilterPanel(
                  state: state,
                  notifier: notifier,
                  searchController: _searchController,
                  onQueryChanged: _setQuery,
                  onClearQuery: _clearQuery,
                ),
              ),
            ),

            // ── List ──────────────────────────────────────────────────
            if (state.isLoading)
              const SliverFillRemaining(
                hasScrollBody: false,
                child: Center(child: CircularProgressIndicator()),
              )
            else if (topics.isEmpty)
              SliverFillRemaining(
                hasScrollBody: false,
                child: _EmptyState(
                  hasAnyTopics: state.totalCount > 0,
                  dueOnly: state.showOnlyDueRevisions,
                  searching: q.isNotEmpty,
                  loadFailed: state.error != null && state.totalCount == 0,
                  onRetry: () => notifier.fetchAll(showErrors: true),
                ),
              )
            else
              SliverPadding(
                // Bottom padding keeps the last card clear of the FAB.
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 96),
                sliver: SliverList.separated(
                  itemCount: topics.length,
                  separatorBuilder: (_, _) => const SizedBox(height: 8),
                  itemBuilder: (context, index) {
                    final topic = topics[index];
                    return _TopicCard(
                      topic: topic,
                      diffColor: _diffColor(topic.difficulty),
                      onToggle: () => notifier.toggleSolved(topic),
                      onReview: () async {
                        final success = await notifier.reviewTopic(topic);
                        if (context.mounted && success) {
                          // Read the topic as the server saved it, so the
                          // message shows the real next review date.
                          final updated = ref
                              .read(dsaNotifierProvider)
                              .topics
                              .where((t) => t.id == topic.id)
                              .firstOrNull;
                          final next = updated?.nextRevisionDate;
                          ScaffoldMessenger.of(context).showSnackBar(
                            SnackBar(
                              content: Text(
                                next != null
                                    ? 'Marked "${topic.topicName}" as reviewed! Next review: $next.'
                                    : 'Marked "${topic.topicName}" as reviewed!',
                              ),
                              backgroundColor: Colors.green,
                            ),
                          );
                        }
                      },
                      onTap: () async {
                        await context.push('/dsa/edit', extra: topic);
                        if (!mounted) return;
                        notifier.fetchAll();
                      },
                      onDelete: () async {
                        if (await _confirmDelete(topic.topicName)) {
                          await notifier.delete(topic.id);
                        }
                      },
                    );
                  },
                ),
              ),
          ],
        ),
      ),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () async {
          await context.push('/dsa/add');
          if (!mounted) return;
          notifier.fetchAll();
        },
        icon: const Icon(Icons.add),
        label: const Text('Add Topic'),
      ),
    );
  }
}

// ── Pinned header delegate ───────────────────────────────────────────────────

class _PinnedHeaderDelegate extends SliverPersistentHeaderDelegate {
  final double height;
  final Color background;
  final Widget child;

  _PinnedHeaderDelegate({
    required this.height,
    required this.background,
    required this.child,
  });

  @override
  double get minExtent => height;

  @override
  double get maxExtent => height;

  @override
  Widget build(
    BuildContext context,
    double shrinkOffset,
    bool overlapsContent,
  ) => Container(color: background, child: child);

  @override
  bool shouldRebuild(covariant _PinnedHeaderDelegate oldDelegate) => true;
}

// ── Empty state ──────────────────────────────────────────────────────────────

class _EmptyState extends StatelessWidget {
  final bool hasAnyTopics;
  final bool dueOnly;
  final bool searching;
  final bool loadFailed;
  final VoidCallback onRetry;

  const _EmptyState({
    required this.hasAnyTopics,
    required this.dueOnly,
    required this.searching,
    required this.loadFailed,
    required this.onRetry,
  });

  @override
  Widget build(BuildContext context) {
    final IconData icon;
    final String message;

    if (loadFailed) {
      icon = Icons.cloud_off;
      message =
          "Couldn't load your topics.\nCheck your connection and try again.";
    } else if (!hasAnyTopics) {
      icon = Icons.code_off;
      message = 'No topics yet.\nTap Add Topic or Sync to import problems!';
    } else if (dueOnly && !searching) {
      icon = Icons.task_alt;
      message = 'No problems due for revision right now! 🎉';
    } else {
      icon = Icons.search_off;
      message = 'No topics match your search or filters.';
    }

    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 32, horizontal: 24),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Icon(icon, size: 72, color: AppColors.textMuted),
          const SizedBox(height: 12),
          Text(
            message,
            textAlign: TextAlign.center,
            style: TextStyle(color: AppColors.textSecondary),
          ),
          if (loadFailed) ...[
            const SizedBox(height: 16),
            OutlinedButton.icon(
              onPressed: onRetry,
              icon: const Icon(Icons.refresh, size: 18),
              label: const Text('Retry'),
            ),
          ],
        ],
      ),
    );
  }
}

// ── Spaced Repetition Due Alert Banner ───────────────────────────────────────

class _SpacedRepetitionAlertBanner extends StatelessWidget {
  final int dueCount;
  final bool isFiltered;
  final VoidCallback onToggleFilter;

  const _SpacedRepetitionAlertBanner({
    required this.dueCount,
    required this.isFiltered,
    required this.onToggleFilter,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [Colors.amber.shade800, Colors.deepOrange.shade600],
        ),
        borderRadius: BorderRadius.circular(12),
        boxShadow: [
          BoxShadow(
            color: Colors.deepOrange.withValues(alpha: 0.25),
            blurRadius: 8,
            offset: const Offset(0, 3),
          ),
        ],
      ),
      child: Row(
        children: [
          const Icon(Icons.alarm_on_rounded, color: Colors.white, size: 24),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '$dueCount Problem${dueCount > 1 ? 's' : ''} Due for Revision',
                  style: const TextStyle(
                    color: Colors.white,
                    fontWeight: FontWeight.bold,
                    fontSize: 13,
                  ),
                ),
                const Text(
                  'Spaced repetition reminder: solved 7 or 14+ days ago.',
                  style: TextStyle(color: Colors.white70, fontSize: 11),
                ),
              ],
            ),
          ),
          const SizedBox(width: 8),
          ElevatedButton(
            onPressed: onToggleFilter,
            style: ElevatedButton.styleFrom(
              backgroundColor: Colors.white,
              foregroundColor: Colors.deepOrange.shade800,
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              visualDensity: VisualDensity.compact,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(8),
              ),
            ),
            child: Text(
              isFiltered ? 'Show All' : 'Review',
              style: const TextStyle(fontSize: 12, fontWeight: FontWeight.bold),
            ),
          ),
        ],
      ),
    );
  }
}

// ── Stats Banner ─────────────────────────────────────────────────────────────

class _StatsBanner extends StatelessWidget {
  final DsaState state;
  const _StatsBanner({required this.state});

  @override
  Widget build(BuildContext context) {
    final progress = state.totalCount == 0
        ? 0.0
        : state.solvedCount / state.totalCount;

    return Container(
      margin: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.surface,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: AppColors.cardBorder, width: 1),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'PROGRESS OVERVIEW',
                    style: AppTheme.mono(
                      fontSize: 10,
                      fontWeight: FontWeight.w700,
                      color: AppColors.textMuted,
                      letterSpacing: 1.0,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Row(
                    children: [
                      Text(
                        '${state.solvedCount}',
                        style: AppTheme.mono(
                          fontSize: 22,
                          fontWeight: FontWeight.w800,
                          color: AppColors.textPrimary,
                        ),
                      ),
                      Text(
                        ' / ${state.totalCount} solved',
                        style: AppTheme.inter(
                          fontSize: 13,
                          color: AppColors.textSecondary,
                        ),
                      ),
                    ],
                  ),
                ],
              ),
              // Streak badge
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 6,
                ),
                decoration: BoxDecoration(
                  color: AppColors.statusAmberBg,
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(
                    color: AppColors.statusAmber.withValues(alpha: 0.35),
                  ),
                ),
                child: Row(
                  children: [
                    const Text('🔥', style: TextStyle(fontSize: 12)),
                    const SizedBox(width: 4),
                    Text(
                      '${state.streak}d streak',
                      style: AppTheme.mono(
                        color: AppColors.statusAmber,
                        fontWeight: FontWeight.bold,
                        fontSize: 12,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          ClipRRect(
            borderRadius: BorderRadius.circular(6),
            child: LinearProgressIndicator(
              value: progress,
              minHeight: 6,
              backgroundColor: AppColors.surfaceElevated,
              valueColor: const AlwaysStoppedAnimation<Color>(
                AppColors.statusGreen,
              ),
            ),
          ),
          const SizedBox(height: 8),
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text(
                '${(progress * 100).toStringAsFixed(0)}% complete',
                style: AppTheme.mono(
                  color: AppColors.textSecondary,
                  fontSize: 11,
                ),
              ),
              Text(
                '${state.pendingCount} remaining',
                style: AppTheme.inter(color: AppColors.textMuted, fontSize: 11),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

// ── Search + Filter Panel ────────────────────────────────────────────────────

class _FilterPanel extends StatelessWidget {
  final DsaState state;
  final DsaNotifier notifier;
  final TextEditingController searchController;
  final ValueChanged<String> onQueryChanged;
  final VoidCallback onClearQuery;

  const _FilterPanel({
    required this.state,
    required this.notifier,
    required this.searchController,
    required this.onQueryChanged,
    required this.onClearQuery,
  });

  @override
  Widget build(BuildContext context) {
    final radius = BorderRadius.circular(12);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        // Search
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 6),
          child: TextField(
            controller: searchController,
            onChanged: onQueryChanged,
            textInputAction: TextInputAction.search,
            style: TextStyle(fontSize: 13, color: AppColors.textPrimary),
            decoration: InputDecoration(
              hintText: 'Search topics',
              hintStyle: TextStyle(fontSize: 13, color: AppColors.textMuted),
              isDense: true,
              filled: true,
              fillColor: AppColors.surface,
              contentPadding: const EdgeInsets.symmetric(vertical: 10),
              prefixIcon: Icon(
                Icons.search,
                size: 18,
                color: AppColors.textMuted,
              ),
              prefixIconConstraints: const BoxConstraints(
                minWidth: 40,
                minHeight: 36,
              ),
              suffixIcon: searchController.text.isEmpty
                  ? null
                  : IconButton(
                      icon: Icon(
                        Icons.close,
                        size: 16,
                        color: AppColors.textMuted,
                      ),
                      tooltip: 'Clear',
                      onPressed: onClearQuery,
                    ),
              suffixIconConstraints: const BoxConstraints(
                minWidth: 40,
                minHeight: 36,
              ),
              border: OutlineInputBorder(
                borderRadius: radius,
                borderSide: BorderSide(color: AppColors.cardBorder),
              ),
              enabledBorder: OutlineInputBorder(
                borderRadius: radius,
                borderSide: BorderSide(color: AppColors.cardBorder),
              ),
              focusedBorder: OutlineInputBorder(
                borderRadius: radius,
                borderSide: BorderSide(color: AppColors.accentLight),
              ),
            ),
          ),
        ),

        // Category row
        SizedBox(
          height: 32,
          child: ListView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.symmetric(horizontal: 16),
            children: [
              _chip(
                label: 'All',
                selected:
                    state.selectedCategory == null &&
                    !state.showOnlyDueRevisions,
                onTap: () {
                  if (state.showOnlyDueRevisions) {
                    notifier.toggleDueRevisionsFilter();
                  }
                  notifier.filterByCategory(null);
                },
              ),
              ...DsaCategory.values.map(
                (c) => _chip(
                  label: c.label,
                  selected: state.selectedCategory == c,
                  onTap: () => notifier.filterByCategory(
                    state.selectedCategory == c ? null : c,
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 4),

        // Difficulty row
        SizedBox(
          height: 32,
          child: ListView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.symmetric(horizontal: 16),
            children: DsaDifficulty.values.map((d) {
              final color = switch (d) {
                DsaDifficulty.easy => AppColors.statusGreen,
                DsaDifficulty.medium => AppColors.statusAmber,
                DsaDifficulty.hard => AppColors.statusRed,
              };
              return _chip(
                label: d.label,
                selected: state.selectedDifficulty == d,
                selectedColor: color,
                onTap: () => notifier.filterByDifficulty(
                  state.selectedDifficulty == d ? null : d,
                ),
              );
            }).toList(),
          ),
        ),
      ],
    );
  }

  Widget _chip({
    required String label,
    required bool selected,
    Color? selectedColor,
    required VoidCallback onTap,
  }) {
    final color = selectedColor ?? AppColors.accentLight;
    return Padding(
      padding: const EdgeInsets.only(right: 6),
      child: GestureDetector(
        onTap: onTap,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 200),
          alignment: Alignment.center,
          padding: const EdgeInsets.symmetric(horizontal: 12),
          decoration: BoxDecoration(
            color: selected ? color.withValues(alpha: 0.15) : AppColors.surface,
            border: Border.all(color: selected ? color : AppColors.cardBorder),
            borderRadius: BorderRadius.circular(20),
          ),
          child: Text(
            label,
            style: TextStyle(
              color: selected ? color : AppColors.textSecondary,
              fontWeight: selected ? FontWeight.bold : FontWeight.normal,
              fontSize: 12,
            ),
          ),
        ),
      ),
    );
  }
}

// ── Topic Card ───────────────────────────────────────────────────────────────

class _TopicCard extends StatelessWidget {
  final DsaTopic topic;
  final Color diffColor;
  final VoidCallback onToggle;
  final VoidCallback onReview;
  final VoidCallback onTap;
  final VoidCallback onDelete;

  const _TopicCard({
    required this.topic,
    required this.diffColor,
    required this.onToggle,
    required this.onReview,
    required this.onTap,
    required this.onDelete,
  });

  Color _platformColor(String? platform) {
    switch (platform?.toUpperCase()) {
      case 'LEETCODE':
        return Colors.amber.shade800;
      case 'CODEFORCES':
        return Colors.blue.shade700;
      default:
        return AppColors.textSecondary;
    }
  }

  void _copyLink(BuildContext context) {
    Clipboard.setData(ClipboardData(text: topic.problemUrl!));
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text('Problem URL copied to clipboard!'),
        duration: Duration(seconds: 1),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final isDue = topic.needsRevision;
    final hasUrl = topic.problemUrl != null && topic.problemUrl!.isNotEmpty;

    return Card(
      elevation: 0,
      margin: EdgeInsets.zero,
      color: isDue ? AppColors.statusAmberBg : AppColors.surface,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: BorderSide(
          color: isDue
              ? AppColors.statusAmber.withValues(alpha: 0.5)
              : AppColors.cardBorder,
          width: 1,
        ),
      ),
      child: InkWell(
        borderRadius: BorderRadius.circular(18),
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  // Solved toggle checkbox
                  GestureDetector(
                    onTap: onToggle,
                    child: AnimatedContainer(
                      duration: const Duration(milliseconds: 200),
                      width: 26,
                      height: 26,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: topic.isSolved
                            ? AppColors.statusGreen
                            : Colors.transparent,
                        border: Border.all(
                          color: topic.isSolved
                              ? AppColors.statusGreen
                              : AppColors.textMuted,
                          width: 2,
                        ),
                      ),
                      child: topic.isSolved
                          ? const Icon(
                              Icons.check,
                              color: Colors.white,
                              size: 16,
                            )
                          : null,
                    ),
                  ),
                  const SizedBox(width: 12),
                  // Topic details
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          topic.topicName,
                          style: AppTheme.mono(
                            fontWeight: FontWeight.bold,
                            fontSize: 14,
                            decoration: topic.isSolved
                                ? TextDecoration.lineThrough
                                : null,
                            color: topic.isSolved
                                ? AppColors.textMuted
                                : AppColors.textPrimary,
                          ),
                        ),
                        const SizedBox(height: 6),
                        Wrap(
                          spacing: 6,
                          runSpacing: 4,
                          children: [
                            if (topic.platform != null &&
                                topic.platform != 'MANUAL')
                              _badge(
                                topic.platform!,
                                _platformColor(topic.platform),
                              ),
                            _badge(topic.category.label, AppColors.accentLight),
                            _badge(topic.difficulty.label, diffColor),
                            if (topic.practiceCount > 0)
                              _badge(
                                '×${topic.practiceCount}',
                                AppColors.statusBlue,
                              ),
                          ],
                        ),
                      ],
                    ),
                  ),
                  // Copy link (available for any topic that has a URL)
                  if (hasUrl)
                    IconButton(
                      icon: Icon(
                        Icons.link,
                        size: 18,
                        color: AppColors.textMuted,
                      ),
                      tooltip: 'Copy problem link',
                      visualDensity: VisualDensity.compact,
                      onPressed: () => _copyLink(context),
                    ),
                  // Delete
                  IconButton(
                    icon: const Icon(
                      Icons.delete_outline,
                      size: 18,
                      color: AppColors.textMuted,
                    ),
                    tooltip: 'Delete',
                    visualDensity: VisualDensity.compact,
                    onPressed: onDelete,
                  ),
                ],
              ),

              // Revision & Spaced Repetition status row
              if (topic.isSolved) ...[
                const SizedBox(height: 8),
                Divider(height: 1, color: AppColors.cardBorder),
                const SizedBox(height: 8),
                Row(
                  children: [
                    if (isDue) ...[
                      const Icon(
                        Icons.replay_circle_filled,
                        size: 16,
                        color: Colors.deepOrange,
                      ),
                      const SizedBox(width: 4),
                      Expanded(
                        child: Text(
                          'Revision Due (${topic.revisionIntervalDays}d interval)',
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(
                            color: Colors.deepOrange,
                            fontSize: 12,
                            fontWeight: FontWeight.bold,
                          ),
                        ),
                      ),
                      ElevatedButton.icon(
                        onPressed: onReview,
                        icon: const Icon(Icons.check, size: 14),
                        label: const Text(
                          'Mark Reviewed',
                          style: TextStyle(fontSize: 11),
                        ),
                        style: ElevatedButton.styleFrom(
                          backgroundColor: Colors.green,
                          foregroundColor: Colors.white,
                          padding: const EdgeInsets.symmetric(
                            horizontal: 10,
                            vertical: 4,
                          ),
                          visualDensity: VisualDensity.compact,
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(6),
                          ),
                        ),
                      ),
                    ] else ...[
                      Icon(
                        Icons.calendar_today_outlined,
                        size: 14,
                        color: AppColors.textMuted,
                      ),
                      const SizedBox(width: 4),
                      Expanded(
                        child: Text(
                          topic.nextRevisionDate != null
                              ? 'Next review: ${topic.nextRevisionDate} (${topic.revisionIntervalDays}d)'
                              : 'Solved on ${topic.solvedDate ?? 'N/A'}',
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(
                            fontSize: 11,
                            color: AppColors.textSecondary,
                          ),
                        ),
                      ),
                    ],
                  ],
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  Widget _badge(String label, Color color) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(20),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: color,
          fontSize: 10,
          fontWeight: FontWeight.w600,
        ),
      ),
    );
  }
}

// ── Sync Profile Bottom Sheet ────────────────────────────────────────────────

class _SyncProfileBottomSheet extends StatefulWidget {
  final WidgetRef parentRef;
  const _SyncProfileBottomSheet({required this.parentRef});

  @override
  State<_SyncProfileBottomSheet> createState() =>
      _SyncProfileBottomSheetState();
}

class _SyncProfileBottomSheetState extends State<_SyncProfileBottomSheet> {
  String _platform = 'LEETCODE';
  final _usernameController = TextEditingController();
  bool _importProblems = true;
  bool _isLoading = false;
  Map<String, dynamic>? _resultStats;
  String? _errorMessage;

  @override
  void dispose() {
    _usernameController.dispose();
    super.dispose();
  }

  Future<void> _handleSync() async {
    final username = _usernameController.text.trim();
    if (username.isEmpty) {
      setState(() => _errorMessage = 'Please enter a username or handle');
      return;
    }

    setState(() {
      _isLoading = true;
      _errorMessage = null;
      _resultStats = null;
    });

    final notifier = widget.parentRef.read(dsaNotifierProvider.notifier);
    final stats = await notifier.syncProfile(
      platform: _platform,
      username: username,
      importProblems: _importProblems,
    );

    if (mounted) {
      setState(() {
        _isLoading = false;
        if (stats != null) {
          _resultStats = stats;
        } else {
          _errorMessage =
              widget.parentRef.read(dsaNotifierProvider).error ??
              'Sync failed.';
        }
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.only(
        left: 20,
        right: 20,
        top: 20,
        bottom: MediaQuery.of(context).viewInsets.bottom + 20,
      ),
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            // Drag handle
            Center(
              child: Container(
                width: 40,
                height: 4,
                margin: const EdgeInsets.only(bottom: 16),
                decoration: BoxDecoration(
                  color: AppColors.cardBorder,
                  borderRadius: BorderRadius.circular(2),
                ),
              ),
            ),
            Row(
              children: [
                Icon(Icons.sync, color: AppColors.accentLight, size: 28),
                const SizedBox(width: 8),
                const Text(
                  'Sync Coding Profile',
                  style: TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
                ),
              ],
            ),
            const SizedBox(height: 6),
            Text(
              'Import your solved questions and automate spaced repetition revision.',
              style: TextStyle(fontSize: 12, color: AppColors.textSecondary),
            ),
            const SizedBox(height: 16),

            // Platform selector
            Row(
              children: [
                Expanded(
                  child: ChoiceChip(
                    label: const Center(child: Text('LeetCode')),
                    selected: _platform == 'LEETCODE',
                    selectedColor: Colors.amber.shade800.withValues(alpha: 0.2),
                    onSelected: (val) {
                      if (val) setState(() => _platform = 'LEETCODE');
                    },
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: ChoiceChip(
                    label: const Center(child: Text('Codeforces')),
                    selected: _platform == 'CODEFORCES',
                    selectedColor: Colors.blue.shade700.withValues(alpha: 0.2),
                    onSelected: (val) {
                      if (val) setState(() => _platform = 'CODEFORCES');
                    },
                  ),
                ),
              ],
            ),
            const SizedBox(height: 16),

            // Username input
            TextField(
              controller: _usernameController,
              decoration: InputDecoration(
                labelText: _platform == 'LEETCODE'
                    ? 'LeetCode Username'
                    : 'Codeforces Handle',
                hintText: _platform == 'LEETCODE'
                    ? 'e.g. neal_wu'
                    : 'e.g. tourist',
                prefixIcon: const Icon(Icons.person),
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(12),
                ),
              ),
            ),
            const SizedBox(height: 12),

            // Import problems switch
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text(
                'Auto-import solved questions',
                style: TextStyle(fontSize: 14),
              ),
              subtitle: const Text(
                'Sets up 7-day spaced repetition revision for every imported problem',
                style: TextStyle(fontSize: 11),
              ),
              value: _importProblems,
              onChanged: (val) => setState(() => _importProblems = val),
            ),
            const SizedBox(height: 12),

            if (_errorMessage != null)
              Container(
                padding: const EdgeInsets.all(10),
                margin: const EdgeInsets.only(bottom: 12),
                decoration: BoxDecoration(
                  color: AppColors.statusRed.withValues(alpha: 0.12),
                  border: Border.all(
                    color: AppColors.statusRed.withValues(alpha: 0.4),
                  ),
                  borderRadius: BorderRadius.circular(8),
                ),
                child: Text(
                  _errorMessage!,
                  style: TextStyle(color: AppColors.statusRed, fontSize: 12),
                ),
              ),

            // Result summary
            if (_resultStats != null) ...[
              Container(
                padding: const EdgeInsets.all(14),
                margin: const EdgeInsets.only(bottom: 16),
                decoration: BoxDecoration(
                  color: AppColors.statusGreen.withValues(alpha: 0.12),
                  border: Border.all(
                    color: AppColors.statusGreen.withValues(alpha: 0.4),
                  ),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        const Icon(
                          Icons.check_circle,
                          color: AppColors.statusGreen,
                          size: 20,
                        ),
                        const SizedBox(width: 8),
                        Text(
                          '${_resultStats!['platform']} Synced!',
                          style: const TextStyle(
                            fontWeight: FontWeight.bold,
                            color: AppColors.statusGreen,
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Text(
                      '• Solved: ${_resultStats!['totalSolved']} problems '
                      '(${_resultStats!['easySolved']} Easy, ${_resultStats!['mediumSolved']} Medium, ${_resultStats!['hardSolved']} Hard)',
                      style: const TextStyle(fontSize: 12),
                    ),
                    if (_resultStats!['rating'] != null)
                      Text(
                        '• Rating: ${_resultStats!['rating']} (${_resultStats!['rank'] ?? 'Rank'})',
                        style: const TextStyle(fontSize: 12),
                      ),
                    if (_resultStats!['ranking'] != null)
                      Text(
                        '• Ranking: ${_resultStats!['ranking']}',
                        style: const TextStyle(fontSize: 12),
                      ),
                    Text(
                      '• Imported to Tracker: ${_resultStats!['importedCount']} questions',
                      style: const TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.bold,
                      ),
                    ),
                  ],
                ),
              ),
            ],

            ElevatedButton(
              onPressed: _isLoading ? null : _handleSync,
              style: ElevatedButton.styleFrom(
                padding: const EdgeInsets.symmetric(vertical: 14),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(12),
                ),
              ),
              child: _isLoading
                  ? const SizedBox(
                      height: 20,
                      width: 20,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Text('Sync Now', style: TextStyle(fontSize: 16)),
            ),
          ],
        ),
      ),
    );
  }
}

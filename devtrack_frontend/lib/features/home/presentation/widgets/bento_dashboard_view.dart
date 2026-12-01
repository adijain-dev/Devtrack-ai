import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/theme/theme_provider.dart';
import '../../../auth/presentation/providers/auth_provider.dart';
import '../../../dsa/presentation/notifiers/dsa_notifier.dart';
import '../../../internship/domain/entities/internship.dart';
import '../../../internship/presentation/notifiers/internship_notifier.dart';
import '../../../notification/presentation/notifiers/notification_notifier.dart';
import '../../../notification/presentation/widgets/notification_center_sheet.dart';
import 'bento_card.dart';
import 'glass_bento_card.dart';
import 'focus_topic_card.dart';
import 'home_helpers.dart';
import 'streak_week_strip.dart';
import 'today_focus_card.dart';
import 'upcoming_interviews_card.dart';

class BentoDashboardView extends ConsumerWidget {
  final ValueChanged<int> onSelectTab;

  const BentoDashboardView({super.key, required this.onSelectTab});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final authState = ref.watch(authNotifierProvider);
    final internshipState = ref.watch(internshipNotifierProvider);
    final dsaState = ref.watch(dsaNotifierProvider);
    final notificationState = ref.watch(notificationNotifierProvider);

    final name = authState.user?.name ?? 'Developer';
    final unreadCount = notificationState.unreadCount;

    // Internship Stats
    final internships = internshipState.internships;
    final totalApps = internships.length;
    final offerCount = internships
        .where((i) => i.status == InternshipStatus.offer)
        .length;
    final interviewCount = internships
        .where((i) => i.status == InternshipStatus.interview)
        .length;
    final appliedCount = internships
        .where((i) => i.status == InternshipStatus.applied)
        .length;
    final rejectedCount = internships
        .where((i) => i.status == InternshipStatus.rejected)
        .length;

    // DSA Stats (the home cards read the rest straight from dsaState)
    final solvedCount = dsaState.solvedCount;
    final topics = dsaState.topics;
    final totalTopics = topics.isNotEmpty ? topics.length : 1;
    final dsaProgress = (solvedCount / totalTopics).clamp(0.0, 1.0);

    // Interviews from today onwards, soonest first
    final upcoming = upcomingInterviewsOf(internships);

    final themeMode = ref.watch(themeNotifierProvider);
    final isDark = themeMode == ThemeMode.dark;

    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(
        child: RefreshIndicator(
          color: AppColors.accent,
          backgroundColor: AppColors.surface,
          onRefresh: () async {
            await Future.wait([
              ref
                  .read(internshipNotifierProvider.notifier)
                  .fetchAll(silent: true),
              ref.read(dsaNotifierProvider.notifier).fetchAll(silent: true),
            ]);
          },
          child: SingleChildScrollView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.symmetric(
              horizontal: 16.0,
              vertical: 12.0,
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                // ── Top Header Bar ───────────────────────────────────────────
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  crossAxisAlignment: CrossAxisAlignment.center,
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Hi, $name 👋',
                            style: AppTheme.inter(
                              fontSize: 22,
                              fontWeight: FontWeight.w700,
                              color: AppColors.textPrimary,
                            ),
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                          const SizedBox(height: 2),
                          Text(
                            'DEVTRACK VELOCITY // ACTIVE',
                            style: AppTheme.mono(
                              fontSize: 10,
                              fontWeight: FontWeight.w600,
                              color: AppColors.accentLight,
                              letterSpacing: 1.1,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        // Quick theme toggle
                        IconButton(
                          icon: Icon(
                            isDark
                                ? Icons.light_mode_outlined
                                : Icons.dark_mode_outlined,
                            size: 20,
                            color: AppColors.textSecondary,
                          ),
                          tooltip: isDark ? 'Light Theme' : 'Dark Theme',
                          onPressed: () {
                            ref
                                .read(themeNotifierProvider.notifier)
                                .toggleTheme(!isDark);
                          },
                        ),
                        // Notifications
                        Stack(
                          children: [
                            IconButton(
                              icon: const Icon(
                                Icons.notifications_none_rounded,
                                size: 22,
                                color: AppColors.textSecondary,
                              ),
                              tooltip: 'Notifications',
                              onPressed: () {
                                showModalBottomSheet(
                                  context: context,
                                  isScrollControlled: true,
                                  backgroundColor: Colors.transparent,
                                  builder: (_) =>
                                      const NotificationCenterSheet(),
                                );
                              },
                            ),
                            if (unreadCount > 0)
                              Positioned(
                                right: 6,
                                top: 6,
                                child: Container(
                                  padding: const EdgeInsets.all(4),
                                  decoration: const BoxDecoration(
                                    color: AppColors.statusRed,
                                    shape: BoxShape.circle,
                                  ),
                                  constraints: const BoxConstraints(
                                    minWidth: 16,
                                    minHeight: 16,
                                  ),
                                  child: Text(
                                    '$unreadCount',
                                    style: AppTheme.mono(
                                      color: Colors.white,
                                      fontSize: 9,
                                      fontWeight: FontWeight.bold,
                                    ),
                                    textAlign: TextAlign.center,
                                  ),
                                ),
                              ),
                          ],
                        ),
                        // Profile
                        IconButton(
                          icon: const Icon(
                            Icons.person_outline_rounded,
                            size: 22,
                            color: AppColors.textSecondary,
                          ),
                          tooltip: 'Profile & Settings',
                          onPressed: () => context.push('/profile'),
                        ),
                      ],
                    ),
                  ],
                ),
                const SizedBox(height: 16),

                // ── 1. Today's Focus ──────────────────────────────────────────
                TodayFocusCard(
                  solvedToday: dsaState.solvedTodayCount,
                  dailyGoal: kDailyDsaGoal,
                  dueRevisions: dsaState.dueRevisionsCount,
                  nextInterview: upcoming.isNotEmpty ? upcoming.first : null,
                  onOpenDsa: () => onSelectTab(1),
                  onOpenApplications: () => onSelectTab(2),
                ),
                const SizedBox(height: 12),

                // ── 2. Streak & weekly activity ───────────────────────────────
                StreakWeekStrip(state: dsaState, onTap: () => onSelectTab(1)),
                const SizedBox(height: 12),

                // ── 3. Upcoming interviews ────────────────────────────────────
                UpcomingInterviewsCard(
                  interviews: upcoming.take(3).toList(),
                  onTap: () => onSelectTab(2),
                ),
                const SizedBox(height: 12),

                // ── 4. Focus topic (weakest DSA category) ─────────────────────
                FocusTopicCard(
                  state: dsaState,
                  onPractice: () => onSelectTab(1),
                ),
                const SizedBox(height: 12),

                // ── BENTO GRID: ROW 2 (Analytics & Velocity Preview) ──────────
                BentoCard(
                  onTap: () => context.push('/analytics'),
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          Row(
                            children: [
                              Container(
                                padding: const EdgeInsets.all(6),
                                decoration: BoxDecoration(
                                  color: AppColors.accent.withValues(
                                    alpha: 0.2,
                                  ),
                                  borderRadius: BorderRadius.circular(8),
                                ),
                                child: const Icon(
                                  Icons.insights_rounded,
                                  color: AppColors.accentLight,
                                  size: 16,
                                ),
                              ),
                              const SizedBox(width: 8),
                              Text(
                                'VELOCITY & CHARTS',
                                style: AppTheme.mono(
                                  fontSize: 11,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textMuted,
                                  letterSpacing: 0.8,
                                ),
                              ),
                            ],
                          ),
                          Row(
                            children: [
                              Text(
                                'View Dashboard',
                                style: AppTheme.inter(
                                  fontSize: 12,
                                  fontWeight: FontWeight.w600,
                                  color: AppColors.accentLight,
                                ),
                              ),
                              const SizedBox(width: 4),
                              const Icon(
                                Icons.arrow_forward_rounded,
                                color: AppColors.accentLight,
                                size: 14,
                              ),
                            ],
                          ),
                        ],
                      ),
                      const SizedBox(height: 14),

                      // Metrics Row
                      Row(
                        children: [
                          Expanded(
                            child: _MetricTile(
                              label: 'Offer Rate',
                              value: totalApps > 0
                                  ? '${((offerCount / totalApps) * 100).toStringAsFixed(0)}%'
                                  : '0%',
                              color: AppColors.statusGreen,
                            ),
                          ),
                          Container(
                            height: 30,
                            width: 1,
                            color: AppColors.cardBorder,
                          ),
                          Expanded(
                            child: _MetricTile(
                              label: 'Interview Rate',
                              value: totalApps > 0
                                  ? '${((interviewCount / totalApps) * 100).toStringAsFixed(0)}%'
                                  : '0%',
                              color: AppColors.statusAmber,
                            ),
                          ),
                          Container(
                            height: 30,
                            width: 1,
                            color: AppColors.cardBorder,
                          ),
                          Expanded(
                            child: _MetricTile(
                              label: 'DSA Progress',
                              value:
                                  '${(dsaProgress * 100).toStringAsFixed(0)}%',
                              color: AppColors.accentLight,
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 14),

                      // Pipeline balance visual strip
                      if (totalApps > 0)
                        ClipRRect(
                          borderRadius: BorderRadius.circular(4),
                          child: SizedBox(
                            height: 6,
                            child: Row(
                              children: [
                                if (offerCount > 0)
                                  Expanded(
                                    flex: offerCount,
                                    child: Container(
                                      color: AppColors.statusGreen,
                                    ),
                                  ),
                                if (interviewCount > 0)
                                  Expanded(
                                    flex: interviewCount,
                                    child: Container(
                                      color: AppColors.statusAmber,
                                    ),
                                  ),
                                if (appliedCount > 0)
                                  Expanded(
                                    flex: appliedCount,
                                    child: Container(
                                      color: AppColors.statusBlue,
                                    ),
                                  ),
                                if (rejectedCount > 0)
                                  Expanded(
                                    flex: rejectedCount,
                                    child: Container(
                                      color: AppColors.statusRed,
                                    ),
                                  ),
                              ],
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),

                // ── BENTO GRID: ROW 3 (The 2 Glass AI Cards as requested) ─────
                // "Glass touch: use light glassmorphism (blur plus a faint gradient border)
                // only on the AI cards, like resume bullets and mock interview, so the AI features feel special."
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    // AI Resume Bullets Glass Card
                    Expanded(
                      child: GlassBentoCard(
                        glowColor: AppColors.accent,
                        onTap: () => context.push('/ai/resume'),
                        padding: const EdgeInsets.all(16),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                Container(
                                  padding: const EdgeInsets.all(8),
                                  decoration: BoxDecoration(
                                    color: AppColors.accent.withValues(
                                      alpha: 0.25,
                                    ),
                                    borderRadius: BorderRadius.circular(10),
                                  ),
                                  child: const Icon(
                                    Icons.auto_awesome_rounded,
                                    color: AppColors.accentLight,
                                    size: 18,
                                  ),
                                ),
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 6,
                                    vertical: 2,
                                  ),
                                  decoration: BoxDecoration(
                                    color: AppColors.statusGreenBg,
                                    borderRadius: BorderRadius.circular(8),
                                    border: Border.all(
                                      color: AppColors.statusGreen.withValues(
                                        alpha: 0.3,
                                      ),
                                    ),
                                  ),
                                  child: Text(
                                    'ATS',
                                    style: AppTheme.mono(
                                      fontSize: 9,
                                      fontWeight: FontWeight.bold,
                                      color: AppColors.statusGreen,
                                    ),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 12),
                            Text(
                              'AI Resume',
                              style: AppTheme.inter(
                                fontSize: 15,
                                fontWeight: FontWeight.bold,
                                color: AppColors.textPrimary,
                              ),
                            ),
                            const SizedBox(height: 4),
                            Text(
                              'Tailored bullets & PDF export',
                              style: AppTheme.inter(
                                fontSize: 11,
                                color: AppColors.textSecondary,
                                height: 1.3,
                              ),
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(width: 12),

                    // AI Mock Interview Glass Card
                    Expanded(
                      child: GlassBentoCard(
                        glowColor: const Color(0xFFEC4899),
                        onTap: () => context.push('/ai/interview'),
                        padding: const EdgeInsets.all(16),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                Container(
                                  padding: const EdgeInsets.all(8),
                                  decoration: BoxDecoration(
                                    color: const Color(
                                      0xFFEC4899,
                                    ).withValues(alpha: 0.22),
                                    borderRadius: BorderRadius.circular(10),
                                  ),
                                  child: const Icon(
                                    Icons.mic_none_rounded,
                                    color: Color(0xFFF472B6),
                                    size: 18,
                                  ),
                                ),
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 6,
                                    vertical: 2,
                                  ),
                                  decoration: BoxDecoration(
                                    color: AppColors.statusAmberBg,
                                    borderRadius: BorderRadius.circular(8),
                                    border: Border.all(
                                      color: AppColors.statusAmber.withValues(
                                        alpha: 0.3,
                                      ),
                                    ),
                                  ),
                                  child: Text(
                                    'VOICE',
                                    style: AppTheme.mono(
                                      fontSize: 9,
                                      fontWeight: FontWeight.bold,
                                      color: AppColors.statusAmber,
                                    ),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 12),
                            Text(
                              'Mock Interview',
                              style: AppTheme.inter(
                                fontSize: 15,
                                fontWeight: FontWeight.bold,
                                color: AppColors.textPrimary,
                              ),
                            ),
                            const SizedBox(height: 4),
                            Text(
                              'Voice STT & chat scorecard',
                              style: AppTheme.inter(
                                fontSize: 11,
                                color: AppColors.textSecondary,
                                height: 1.3,
                              ),
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ],
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 24),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _MetricTile extends StatelessWidget {
  final String label;
  final String value;
  final Color color;

  const _MetricTile({
    required this.label,
    required this.value,
    required this.color,
  });

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        Text(
          value,
          style: AppTheme.mono(
            fontSize: 18,
            fontWeight: FontWeight.w800,
            color: color,
          ),
        ),
        const SizedBox(height: 2),
        Text(
          label,
          style: AppTheme.inter(fontSize: 11, color: AppColors.textSecondary),
        ),
      ],
    );
  }
}

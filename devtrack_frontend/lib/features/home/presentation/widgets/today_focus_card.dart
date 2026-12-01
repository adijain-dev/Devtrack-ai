import 'package:flutter/material.dart';
import '../../../../core/theme/app_theme.dart';
import 'bento_card.dart';
import 'home_helpers.dart';
import 'neumorphic_progress_ring.dart';

/// Top card of the home screen: what needs your attention today.
class TodayFocusCard extends StatelessWidget {
  final int solvedToday;
  final int dailyGoal;
  final int dueRevisions;
  final UpcomingInterview? nextInterview;
  final VoidCallback onOpenDsa;
  final VoidCallback onOpenApplications;

  const TodayFocusCard({
    super.key,
    required this.solvedToday,
    required this.dailyGoal,
    required this.dueRevisions,
    required this.nextInterview,
    required this.onOpenDsa,
    required this.onOpenApplications,
  });

  @override
  Widget build(BuildContext context) {
    final goalDone = solvedToday >= dailyGoal;
    final progress = dailyGoal == 0
        ? 0.0
        : (solvedToday / dailyGoal).clamp(0.0, 1.0);
    final remaining = dailyGoal - solvedToday;

    final interview = nextInterview;

    return BentoCard(
      padding: const EdgeInsets.all(16),
      borderColor: AppColors.accent.withValues(alpha: 0.35),
      gradient: LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [AppColors.accent.withValues(alpha: 0.16), AppColors.surface],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            "TODAY'S FOCUS",
            style: AppTheme.mono(
              fontSize: 11,
              fontWeight: FontWeight.w700,
              color: AppColors.accentLight,
              letterSpacing: 1.0,
            ),
          ),
          const SizedBox(height: 14),
          Row(
            children: [
              NeumorphicProgressRing(
                progress: progress,
                size: 64,
                strokeWidth: 6,
                progressColor: goalDone
                    ? AppColors.statusGreen
                    : AppColors.accentLight,
                centerChild: Text(
                  '$solvedToday/$dailyGoal',
                  style: AppTheme.mono(
                    fontSize: 13,
                    fontWeight: FontWeight.bold,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
              const SizedBox(width: 16),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      goalDone
                          ? 'Daily goal complete'
                          : 'Solve $remaining more ${remaining == 1 ? 'problem' : 'problems'} today',
                      style: AppTheme.inter(
                        fontSize: 15,
                        fontWeight: FontWeight.bold,
                        color: AppColors.textPrimary,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      goalDone
                          ? 'Come back tomorrow to keep your streak going.'
                          : '$solvedToday of $dailyGoal problems done',
                      style: AppTheme.inter(
                        fontSize: 12,
                        color: AppColors.textSecondary,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),
          _FocusRow(
            icon: Icons.replay_circle_filled_rounded,
            color: AppColors.statusAmber,
            text: dueRevisions > 0
                ? '$dueRevisions ${dueRevisions == 1 ? 'revision' : 'revisions'} due today'
                : 'No revisions due',
            actionLabel: dueRevisions > 0 ? 'Review' : null,
            onTap: dueRevisions > 0 ? onOpenDsa : null,
          ),
          const SizedBox(height: 8),
          _FocusRow(
            icon: Icons.event_available_rounded,
            color: AppColors.statusBlue,
            text: interview != null
                ? '${interview.internship.companyName}, ${countdownLabel(interview.when).toLowerCase()}'
                : 'No upcoming interviews',
            actionLabel: interview != null ? 'View' : null,
            onTap: interview != null ? onOpenApplications : null,
          ),
        ],
      ),
    );
  }
}

class _FocusRow extends StatelessWidget {
  final IconData icon;
  final Color color;
  final String text;
  final String? actionLabel;
  final VoidCallback? onTap;

  const _FocusRow({
    required this.icon,
    required this.color,
    required this.text,
    this.actionLabel,
    this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final active = onTap != null;
    final rowColor = active ? color : AppColors.textMuted;

    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
        decoration: BoxDecoration(
          color: rowColor.withValues(alpha: 0.10),
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: rowColor.withValues(alpha: 0.25)),
        ),
        child: Row(
          children: [
            Icon(icon, size: 18, color: rowColor),
            const SizedBox(width: 10),
            Expanded(
              child: Text(
                text,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: AppTheme.inter(
                  fontSize: 13,
                  fontWeight: FontWeight.w600,
                  color: active ? AppColors.textPrimary : AppColors.textMuted,
                ),
              ),
            ),
            if (actionLabel != null) ...[
              const SizedBox(width: 8),
              Text(
                actionLabel!,
                style: AppTheme.inter(
                  fontSize: 12,
                  fontWeight: FontWeight.bold,
                  color: color,
                ),
              ),
              Icon(Icons.chevron_right_rounded, size: 18, color: color),
            ],
          ],
        ),
      ),
    );
  }
}

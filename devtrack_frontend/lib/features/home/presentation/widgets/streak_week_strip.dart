import 'package:flutter/material.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../dsa/presentation/providers/dsa_state.dart';
import 'bento_card.dart';

/// Last 7 days of DSA activity plus the current streak.
class StreakWeekStrip extends StatelessWidget {
  final DsaState state;
  final VoidCallback? onTap;

  const StreakWeekStrip({super.key, required this.state, this.onTap});

  static const _weekdayLetters = ['M', 'T', 'W', 'T', 'F', 'S', 'S'];

  @override
  Widget build(BuildContext context) {
    final now = DateTime.now();
    // Oldest day first, today last.
    final days = List.generate(
      7,
      (i) => DateTime(now.year, now.month, now.day - (6 - i)),
    );

    final solvedDays = state.solvedDays;
    final streak = state.streak;
    final weekSolved = state.solvedInLastDays(7);

    return BentoCard(
      onTap: onTap,
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text(
                'THIS WEEK',
                style: AppTheme.mono(
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textMuted,
                  letterSpacing: 0.8,
                ),
              ),
              _StreakPill(streak: streak),
            ],
          ),
          const SizedBox(height: 14),
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              for (var i = 0; i < days.length; i++)
                _DayDot(
                  label: _weekdayLetters[days[i].weekday - 1],
                  active: solvedDays.contains(DsaState.dayKey(days[i])),
                  isToday: i == days.length - 1,
                ),
            ],
          ),
          const SizedBox(height: 12),
          Text(
            streak == 0
                ? 'Solve a problem today to start a streak.'
                : '$weekSolved ${weekSolved == 1 ? 'problem' : 'problems'} solved in the last 7 days',
            style: AppTheme.inter(fontSize: 12, color: AppColors.textSecondary),
          ),
        ],
      ),
    );
  }
}

class _StreakPill extends StatelessWidget {
  final int streak;
  const _StreakPill({required this.streak});

  @override
  Widget build(BuildContext context) {
    final hasStreak = streak > 0;
    final color = hasStreak ? AppColors.statusAmber : AppColors.textMuted;

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(
        color: hasStreak ? AppColors.statusAmberBg : AppColors.surfaceElevated,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: color.withValues(alpha: 0.3)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(hasStreak ? '🔥' : '💤', style: const TextStyle(fontSize: 11)),
          const SizedBox(width: 4),
          Text(
            '${streak}d streak',
            style: AppTheme.mono(
              fontSize: 11,
              fontWeight: FontWeight.bold,
              color: color,
            ),
          ),
        ],
      ),
    );
  }
}

class _DayDot extends StatelessWidget {
  final String label;
  final bool active;
  final bool isToday;

  const _DayDot({
    required this.label,
    required this.active,
    required this.isToday,
  });

  @override
  Widget build(BuildContext context) {
    final Color borderColor;
    if (active) {
      borderColor = AppColors.statusGreen;
    } else if (isToday) {
      borderColor = AppColors.accentLight;
    } else {
      borderColor = AppColors.cardBorder;
    }

    return Column(
      children: [
        Text(
          label,
          style: AppTheme.mono(
            fontSize: 11,
            fontWeight: isToday ? FontWeight.bold : FontWeight.w500,
            color: isToday ? AppColors.textPrimary : AppColors.textMuted,
          ),
        ),
        const SizedBox(height: 6),
        Container(
          width: 32,
          height: 32,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            color: active ? AppColors.statusGreen : AppColors.surfaceElevated,
            border: Border.all(color: borderColor, width: isToday ? 1.5 : 1),
          ),
          child: active
              ? const Icon(Icons.check_rounded, size: 18, color: Colors.white)
              : null,
        ),
      ],
    );
  }
}

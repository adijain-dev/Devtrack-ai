import 'package:flutter/material.dart';
import '../../../../core/theme/app_theme.dart';
import 'bento_card.dart';
import 'home_helpers.dart';

/// Next few interviews with a countdown. Pass at most 3 items.
class UpcomingInterviewsCard extends StatelessWidget {
  final List<UpcomingInterview> interviews;
  final VoidCallback onTap;

  const UpcomingInterviewsCard({
    super.key,
    required this.interviews,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return BentoCard(
      onTap: onTap,
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.all(6),
                decoration: BoxDecoration(
                  color: AppColors.statusBlueBg,
                  borderRadius: BorderRadius.circular(8),
                ),
                child: const Icon(
                  Icons.event_available_rounded,
                  color: AppColors.statusBlue,
                  size: 16,
                ),
              ),
              const SizedBox(width: 8),
              Text(
                'UPCOMING INTERVIEWS',
                style: AppTheme.mono(
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textMuted,
                  letterSpacing: 0.8,
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          if (interviews.isEmpty) ...[
            Text(
              'No interviews scheduled',
              style: AppTheme.inter(
                fontSize: 13,
                fontWeight: FontWeight.w600,
                color: AppColors.textPrimary,
              ),
            ),
            const SizedBox(height: 2),
            Text(
              'Add an interview date to an application and it will show up here.',
              style: AppTheme.inter(
                fontSize: 11,
                color: AppColors.textSecondary,
                height: 1.3,
              ),
            ),
          ] else
            for (var i = 0; i < interviews.length; i++) ...[
              if (i > 0)
                const Padding(
                  padding: EdgeInsets.symmetric(vertical: 10),
                  child: Divider(height: 1),
                ),
              _InterviewRow(item: interviews[i]),
            ],
        ],
      ),
    );
  }
}

class _InterviewRow extends StatelessWidget {
  final UpcomingInterview item;
  const _InterviewRow({required this.item});

  @override
  Widget build(BuildContext context) {
    final label = countdownLabel(item.when);
    final soon = label == 'Today' || label == 'Tomorrow';
    final pillColor = soon ? AppColors.statusAmber : AppColors.statusBlue;
    final pillBg = soon ? AppColors.statusAmberBg : AppColors.statusBlueBg;

    return Row(
      children: [
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                item.internship.companyName,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: AppTheme.inter(
                  fontSize: 13,
                  fontWeight: FontWeight.bold,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                '${item.internship.role}, ${formatInterviewWhen(item.when)}',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: AppTheme.inter(
                  fontSize: 11,
                  color: AppColors.textSecondary,
                ),
              ),
            ],
          ),
        ),
        const SizedBox(width: 8),
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
          decoration: BoxDecoration(
            color: pillBg,
            borderRadius: BorderRadius.circular(10),
            border: Border.all(color: pillColor.withValues(alpha: 0.3)),
          ),
          child: Text(
            label,
            style: AppTheme.mono(
              fontSize: 10,
              fontWeight: FontWeight.bold,
              color: pillColor,
            ),
          ),
        ),
      ],
    );
  }
}

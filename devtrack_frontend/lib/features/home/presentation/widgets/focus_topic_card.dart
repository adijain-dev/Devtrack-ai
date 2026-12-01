import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../dsa/domain/entities/dsa_topic.dart';
import '../../../dsa/presentation/providers/dsa_state.dart';
import 'bento_card.dart';

/// Shows the DSA category that needs the most practice.
class FocusTopicCard extends StatelessWidget {
  final DsaState state;
  final VoidCallback onPractice;

  const FocusTopicCard({
    super.key,
    required this.state,
    required this.onPractice,
  });

  @override
  Widget build(BuildContext context) {
    final weakest = state.weakestCategory;
    final hasTopics = state.topics.isNotEmpty;

    return BentoCard(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.all(6),
                decoration: BoxDecoration(
                  color: AppColors.statusAmberBg,
                  borderRadius: BorderRadius.circular(8),
                ),
                child: const Icon(
                  Icons.track_changes_rounded,
                  color: AppColors.statusAmber,
                  size: 16,
                ),
              ),
              const SizedBox(width: 8),
              Text(
                'FOCUS TOPIC',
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
          if (!hasTopics) ...[
            _message(
              'Add your first DSA problem',
              'Once you track a few problems, DevTrack finds the topic that needs the most practice.',
            ),
            const SizedBox(height: 12),
            _PracticeButton(label: 'Open DSA tracker', onPressed: onPractice),
          ] else if (weakest == null) ...[
            _message(
              'Every tracked problem is solved',
              'Add new problems to keep improving.',
            ),
            const SizedBox(height: 12),
            _PracticeButton(label: 'Add problems', onPressed: onPractice),
          ] else ...[
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              crossAxisAlignment: CrossAxisAlignment.end,
              children: [
                Flexible(
                  child: Text(
                    weakest.category.label,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: AppTheme.inter(
                      fontSize: 17,
                      fontWeight: FontWeight.bold,
                      color: AppColors.textPrimary,
                    ),
                  ),
                ),
                const SizedBox(width: 8),
                Text(
                  '${weakest.solved}/${weakest.total} solved',
                  style: AppTheme.mono(
                    fontSize: 12,
                    color: AppColors.textSecondary,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            ClipRRect(
              borderRadius: BorderRadius.circular(6),
              child: LinearProgressIndicator(
                value: weakest.solved / weakest.total,
                minHeight: 6,
                backgroundColor: AppColors.surfaceElevated,
                valueColor: const AlwaysStoppedAnimation<Color>(
                  AppColors.statusAmber,
                ),
              ),
            ),
            const SizedBox(height: 4),
            Text(
              'Your lowest completion rate right now.',
              style: AppTheme.inter(fontSize: 11, color: AppColors.textMuted),
            ),
            const SizedBox(height: 14),
            Row(
              children: [
                Expanded(
                  child: _PracticeButton(
                    label: 'Practice',
                    onPressed: onPractice,
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: () => context.push('/ai/interview'),
                    icon: const Icon(Icons.mic_none_rounded, size: 16),
                    label: const Text('Mock interview'),
                    style: OutlinedButton.styleFrom(
                      foregroundColor: AppColors.accentLight,
                      side: BorderSide(
                        color: AppColors.accent.withValues(alpha: 0.5),
                      ),
                      padding: const EdgeInsets.symmetric(vertical: 12),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                      textStyle: AppTheme.inter(
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ],
        ],
      ),
    );
  }

  Widget _message(String title, String body) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          title,
          style: AppTheme.inter(
            fontSize: 14,
            fontWeight: FontWeight.w600,
            color: AppColors.textPrimary,
          ),
        ),
        const SizedBox(height: 2),
        Text(
          body,
          style: AppTheme.inter(
            fontSize: 11,
            color: AppColors.textSecondary,
            height: 1.3,
          ),
        ),
      ],
    );
  }
}

class _PracticeButton extends StatelessWidget {
  final String label;
  final VoidCallback onPressed;

  const _PracticeButton({required this.label, required this.onPressed});

  @override
  Widget build(BuildContext context) {
    return ElevatedButton(
      onPressed: onPressed,
      style: ElevatedButton.styleFrom(
        backgroundColor: AppColors.accent,
        foregroundColor: Colors.white,
        padding: const EdgeInsets.symmetric(vertical: 12),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        textStyle: AppTheme.inter(fontSize: 12, fontWeight: FontWeight.w600),
      ),
      child: Text(label),
    );
  }
}

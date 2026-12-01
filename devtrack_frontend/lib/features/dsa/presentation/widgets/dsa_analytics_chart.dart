import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';
import '../../../../core/theme/app_theme.dart';
import '../../domain/entities/dsa_topic.dart';
import '../providers/dsa_state.dart';

class DsaAnalyticsChart extends StatefulWidget {
  final DsaState state;

  const DsaAnalyticsChart({super.key, required this.state});

  @override
  State<DsaAnalyticsChart> createState() => _DsaAnalyticsChartState();
}

class _DiffStat {
  final String label;
  final Color color;
  final int solved;
  final int total;

  const _DiffStat({
    required this.label,
    required this.color,
    required this.solved,
    required this.total,
  });
}

class _DsaAnalyticsChartState extends State<DsaAnalyticsChart> {
  int _touchedIndex = -1;

  _DiffStat _statFor(DsaDifficulty difficulty, String label, Color color) {
    final all = widget.state.topics
        .where((t) => t.difficulty == difficulty)
        .toList();
    return _DiffStat(
      label: label,
      color: color,
      solved: all.where((t) => t.isSolved).length,
      total: all.length,
    );
  }

  @override
  Widget build(BuildContext context) {
    if (widget.state.topics.isEmpty) {
      return const SizedBox.shrink();
    }

    final stats = [
      _statFor(DsaDifficulty.easy, 'Easy', AppColors.statusGreen),
      _statFor(DsaDifficulty.medium, 'Medium', AppColors.statusAmber),
      _statFor(DsaDifficulty.hard, 'Hard', AppColors.statusRed),
    ];
    final totalSolved = widget.state.solvedCount;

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
          Text(
            'DIFFICULTY BREAKDOWN',
            style: AppTheme.mono(
              fontSize: 10,
              fontWeight: FontWeight.w700,
              color: AppColors.textMuted,
              letterSpacing: 1.0,
            ),
          ),
          const SizedBox(height: 14),
          Row(
            children: [
              // Donut with the total in the middle
              SizedBox(
                width: 120,
                height: 120,
                child: Stack(
                  alignment: Alignment.center,
                  children: [
                    PieChart(
                      PieChartData(
                        pieTouchData: PieTouchData(
                          touchCallback: (event, response) {
                            setState(() {
                              if (!event.isInterestedForInteractions ||
                                  response == null ||
                                  response.touchedSection == null) {
                                _touchedIndex = -1;
                                return;
                              }
                              _touchedIndex =
                                  response.touchedSection!.touchedSectionIndex;
                            });
                          },
                        ),
                        borderData: FlBorderData(show: false),
                        sectionsSpace: totalSolved == 0 ? 0 : 3,
                        centerSpaceRadius: 40,
                        sections: _sections(stats, totalSolved),
                      ),
                    ),
                    IgnorePointer(
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Text(
                            '$totalSolved',
                            style: AppTheme.mono(
                              fontSize: 20,
                              fontWeight: FontWeight.w800,
                              color: AppColors.textPrimary,
                            ),
                          ),
                          Text(
                            'solved',
                            style: AppTheme.inter(
                              fontSize: 10,
                              color: AppColors.textMuted,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 20),
              // Solved / total per difficulty
              Expanded(
                child: Column(
                  children: [
                    for (var i = 0; i < stats.length; i++) ...[
                      if (i > 0) const SizedBox(height: 12),
                      _DifficultyRow(stat: stats[i]),
                    ],
                  ],
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  List<PieChartSectionData> _sections(List<_DiffStat> stats, int totalSolved) {
    // Nothing solved yet: show a plain empty ring instead of a blank chart.
    if (totalSolved == 0) {
      return [
        PieChartSectionData(
          color: AppColors.surfaceElevated,
          value: 1,
          showTitle: false,
          radius: 18,
        ),
      ];
    }

    // Zero-count difficulties are skipped, so touch indexes are counted
    // over the visible sections only.
    final visible = stats.where((s) => s.solved > 0).toList();
    return [
      for (var i = 0; i < visible.length; i++)
        PieChartSectionData(
          color: visible[i].color,
          value: visible[i].solved.toDouble(),
          showTitle: false,
          radius: i == _touchedIndex ? 24 : 18,
        ),
    ];
  }
}

class _DifficultyRow extends StatelessWidget {
  final _DiffStat stat;
  const _DifficultyRow({required this.stat});

  @override
  Widget build(BuildContext context) {
    final progress = stat.total == 0 ? 0.0 : stat.solved / stat.total;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Container(
              width: 8,
              height: 8,
              decoration: BoxDecoration(
                color: stat.color,
                borderRadius: BorderRadius.circular(2),
              ),
            ),
            const SizedBox(width: 6),
            Text(
              stat.label,
              style: AppTheme.inter(
                fontSize: 12,
                color: AppColors.textSecondary,
              ),
            ),
            const Spacer(),
            Text(
              '${stat.solved}/${stat.total}',
              style: AppTheme.mono(
                fontSize: 12,
                fontWeight: FontWeight.w700,
                color: AppColors.textPrimary,
              ),
            ),
          ],
        ),
        const SizedBox(height: 5),
        ClipRRect(
          borderRadius: BorderRadius.circular(4),
          child: LinearProgressIndicator(
            value: progress,
            minHeight: 5,
            backgroundColor: AppColors.surfaceElevated,
            valueColor: AlwaysStoppedAnimation<Color>(stat.color),
          ),
        ),
      ],
    );
  }
}

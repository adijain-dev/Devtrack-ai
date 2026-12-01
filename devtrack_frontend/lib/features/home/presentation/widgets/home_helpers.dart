import '../../../internship/domain/entities/internship.dart';

/// Target number of DSA problems to solve per day.
const int kDailyDsaGoal = 3;

/// Lightweight holder for an internship paired with its parsed interview date.
class UpcomingInterview {
  final Internship internship;
  final DateTime when;

  const UpcomingInterview({
    required this.internship,
    required this.when,
  });
}

/// Returns all upcoming interviews from today onwards, sorted soonest first.
List<UpcomingInterview> upcomingInterviewsOf(List<Internship> internships) {
  final now = DateTime.now();
  final startOfToday = DateTime(now.year, now.month, now.day);
  final result = <UpcomingInterview>[];

  for (final item in internships) {
    final raw = item.interviewDate;
    if (raw == null || raw.trim().isEmpty) continue;

    final dt = DateTime.tryParse(raw);
    if (dt == null) continue;

    // Only include today or future interviews
    if (dt.isBefore(startOfToday)) continue;

    result.add(UpcomingInterview(internship: item, when: dt));
  }

  result.sort((a, b) => a.when.compareTo(b.when));
  return result;
}

/// Human readable relative badge label: "Today", "Tomorrow", "In 3 days", etc.
String countdownLabel(DateTime when) {
  final now = DateTime.now();
  final today = DateTime(now.year, now.month, now.day);
  final target = DateTime(when.year, when.month, when.day);
  final diffDays = target.difference(today).inDays;

  if (diffDays == 0) return 'Today';
  if (diffDays == 1) return 'Tomorrow';
  if (diffDays > 1) return 'In $diffDays days';
  if (diffDays == -1) return 'Yesterday';
  return '${-diffDays} days ago';
}

const List<String> _months = [
  'Jan',
  'Feb',
  'Mar',
  'Apr',
  'May',
  'Jun',
  'Jul',
  'Aug',
  'Sep',
  'Oct',
  'Nov',
  'Dec',
];

/// Formats an interview timestamp for list displays (e.g. "Nov 15 at 2:00 PM").
String formatInterviewWhen(DateTime when) {
  final month = _months[when.month - 1];
  final hour = when.hour > 12
      ? when.hour - 12
      : (when.hour == 0 ? 12 : when.hour);
  final period = when.hour >= 12 ? 'PM' : 'AM';
  final min = when.minute.toString().padLeft(2, '0');

  if (when.hour == 0 && when.minute == 0) {
    return '$month ${when.day}';
  }
  return '$month ${when.day} at $hour:$min $period';
}


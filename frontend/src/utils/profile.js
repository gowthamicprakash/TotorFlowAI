export const TEACHING_CATEGORIES = [
  'Dance',
  'Tuition',
  'Music',
  'Yoga',
  'Fitness',
  'Swimming',
  'Other',
];

export const TIMEZONES = [
  { value: 'Asia/Kolkata', label: 'India Standard Time (Asia/Kolkata)' },
  { value: 'Asia/Dubai', label: 'Gulf Standard Time (Asia/Dubai)' },
  { value: 'Asia/Singapore', label: 'Singapore Time (Asia/Singapore)' },
  { value: 'Europe/London', label: 'UK Time (Europe/London)' },
  { value: 'America/New_York', label: 'US Eastern Time (America/New_York)' },
  { value: 'UTC', label: 'Coordinated Universal Time (UTC)' },
];

export const LOCALES = [
  { value: 'en-IN', label: 'English (India)' },
  { value: 'en-US', label: 'English (United States)' },
  { value: 'en-GB', label: 'English (United Kingdom)' },
];

export const DEFAULT_PROFILE = {
  fullName: '',
  businessName: '',
  teachingCategory: 'Dance',
  timezone: 'Asia/Kolkata',
  locale: 'en-IN',
};

export function profileFormFromUser(user) {
  return {
    fullName: user?.fullName || '',
    businessName: user?.businessName || '',
    teachingCategory: user?.teachingCategory || DEFAULT_PROFILE.teachingCategory,
    timezone: user?.timezone || DEFAULT_PROFILE.timezone,
    locale: user?.locale || DEFAULT_PROFILE.locale,
  };
}

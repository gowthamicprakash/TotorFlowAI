import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { CheckCircle2, Sparkles } from 'lucide-react';
import AuthShell from '../components/AuthShell';
import { Badge, Button, ErrorBanner, Field, Input, Select } from '../components/ui';
import { useApp } from '../context/AppContext';
import api from '../services/api';
import { getErrorMessage } from '../utils/format';
import {
  DEFAULT_PROFILE,
  LOCALES,
  TEACHING_CATEGORIES,
  TIMEZONES,
  profileFormFromUser,
} from '../utils/profile';

export default function Onboarding() {
  const { user, updateUser, refreshProfile } = useApp();
  const navigate = useNavigate();
  const [form, setForm] = useState(() => profileFormFromUser(user));
  const [status, setStatus] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    api
      .get('/onboarding/status')
      .then((res) => {
        if (active) setStatus(res.data);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, []);

  const update = (field) => (event) =>
    setForm((current) => ({ ...current, [field]: event.target.value }));

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    if (!form.fullName.trim() || !form.businessName.trim()) {
      setError('Your name and business name are required.');
      return;
    }
    setLoading(true);
    try {
      const res = await api.put('/onboarding', form);
      updateUser(res.data);
      await refreshProfile();
      navigate('/ai-assistant', { replace: true });
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  const categories = TEACHING_CATEGORIES.includes(form.teachingCategory)
    ? TEACHING_CATEGORIES
    : [form.teachingCategory, ...TEACHING_CATEGORIES].filter(Boolean);

  const completed = status?.completed ?? user?.onboardingCompleted;

  return (
    <AuthShell>
      <div className="mb-7">
        <div className="mb-5 flex items-center gap-2 lg:hidden">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600 text-sm font-bold text-white">
            T
          </div>
          <span className="text-lg font-extrabold text-slate-900">
            TutorFlow <span className="text-xs font-semibold text-indigo-600">AI</span>
          </span>
        </div>
        <p className="text-[11px] font-bold uppercase tracking-wider text-indigo-600">Educator onboarding</p>
        <h2 className="mt-1 text-2xl font-black tracking-tight text-slate-900">Set up your teaching profile</h2>
        <p className="mt-1 text-xs text-slate-500">
          This personalises your workspace. A Main Branch is already ready for your students.
        </p>
      </div>

      {completed && (
        <div className="mb-5 flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50/70 px-3 py-2.5 text-[11px] font-medium text-emerald-700">
          <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 shrink-0" />
          <span>Your onboarding is complete. Review the details below or continue to the assistant.</span>
        </div>
      )}

      <form onSubmit={handleSubmit} className="space-y-3.5">
        {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}

        <Field label="Display name" required>
          <Input
            required
            autoComplete="name"
            placeholder="Ananya Sharma"
            value={form.fullName}
            onChange={update('fullName')}
          />
        </Field>

        <Field label="Business or academy name" required>
          <Input
            required
            placeholder="Nrtya Vihara Academy"
            value={form.businessName}
            onChange={update('businessName')}
          />
        </Field>

        <Field label="Teaching category" required>
          <Select value={form.teachingCategory} onChange={update('teachingCategory')}>
            {categories.map((category) => (
              <option key={category} value={category}>
                {category}
              </option>
            ))}
          </Select>
        </Field>

        <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2">
          <Field label="Time zone">
            <Select value={form.timezone} onChange={update('timezone')}>
              {TIMEZONES.map((zone) => (
                <option key={zone.value} value={zone.value}>
                  {zone.label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Locale">
            <Select value={form.locale} onChange={update('locale')}>
              {LOCALES.map((locale) => (
                <option key={locale.value} value={locale.value}>
                  {locale.label}
                </option>
              ))}
            </Select>
          </Field>
        </div>

        <Button type="submit" loading={loading} className="w-full" size="lg" icon={Sparkles}>
          Save &amp; open assistant
        </Button>
      </form>

      <div className="mt-5 flex items-center justify-between">
        {status && (
          <Badge tone={status.completed ? 'emerald' : 'amber'}>
            {status.completed ? 'Onboarding complete' : 'Finish your profile'}
          </Badge>
        )}
        {completed && (
          <button
            type="button"
            onClick={() => navigate('/ai-assistant', { replace: true })}
            className="text-xs font-bold text-slate-500 hover:text-indigo-600"
          >
            Skip for now
          </button>
        )}
      </div>

      <p className="mt-4 text-center text-[10px] text-slate-400">
        You can change these details any time in Settings.
      </p>
    </AuthShell>
  );
}

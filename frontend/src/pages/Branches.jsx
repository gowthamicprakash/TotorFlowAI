import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Building2,
  Plus,
  Pencil,
  MapPin,
  Phone,
  Mail,
  Users,
  CheckCircle2,
  Archive,
  RotateCcw,
  Search,
  Eye,
  Hash,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import api from '../services/api';
import { useToast } from '../components/Toast';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorBanner,
  Field,
  Input,
  LoadingBlock,
  Modal,
  PageHeader,
} from '../components/ui';
import { cn, getErrorMessage } from '../utils/format';

const emptyForm = {
  name: '',
  branchCode: '',
  address: '',
  city: '',
  state: '',
  postalCode: '',
  contactNumber: '',
  email: '',
};

const STATUS_TABS = [
  { key: 'ACTIVE', label: 'Active' },
  { key: 'ARCHIVED', label: 'Archived' },
  { key: 'ALL', label: 'All' },
];

const isArchived = (branch) => branch?.status === 'ARCHIVED';

export default function Branches() {
  const { selectedBranch, changeBranch, refreshBranches } = useApp();
  const toast = useToast();
  const navigate = useNavigate();

  const [list, setList] = useState([]);
  const [allBranches, setAllBranches] = useState([]);
  const [statusFilter, setStatusFilter] = useState('ACTIVE');
  const [search, setSearch] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [refreshTick, setRefreshTick] = useState(0);

  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(emptyForm);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState('');

  const [archiveTarget, setArchiveTarget] = useState(null);
  const [restoreTarget, setRestoreTarget] = useState(null);
  const [actionSaving, setActionSaving] = useState(false);
  const [dialogError, setDialogError] = useState('');

  useEffect(() => {
    const timer = setTimeout(() => setDebouncedSearch(search.trim()), 350);
    return () => clearTimeout(timer);
  }, [search]);

  useEffect(() => {
    let active = true;
    const load = async () => {
      setLoading(true);
      setError('');
      try {
        const params = new URLSearchParams({ status: statusFilter });
        if (debouncedSearch) params.set('search', debouncedSearch);
        const res = await api.get(`/branches?${params.toString()}`);
        if (active) setList(res.data || []);
      } catch (err) {
        if (active) setError(getErrorMessage(err));
      } finally {
        if (active) setLoading(false);
      }
    };
    load();
    return () => {
      active = false;
    };
  }, [statusFilter, debouncedSearch, refreshTick]);

  useEffect(() => {
    let active = true;
    api
      .get('/branches?status=ALL')
      .then((res) => {
        if (active) setAllBranches(res.data || []);
      })
      .catch(() => {
        if (active) setAllBranches([]);
      });
    return () => {
      active = false;
    };
  }, [refreshTick]);

  const activeBranches = allBranches.filter((branch) => !isArchived(branch));
  const archivedBranches = allBranches.filter(isArchived);
  const totalActiveStudents = activeBranches.reduce(
    (sum, branch) => sum + Number(branch.activeStudentCount || 0),
    0
  );

  const openCreate = () => {
    setEditing(null);
    setForm(emptyForm);
    setFormError('');
    setOpen(true);
  };

  const openEdit = (branch) => {
    setEditing(branch);
    setForm({
      name: branch.name || '',
      branchCode: branch.branchCode || '',
      address: branch.address || '',
      city: branch.city || '',
      state: branch.state || '',
      postalCode: branch.postalCode || '',
      contactNumber: branch.contactNumber || '',
      email: branch.email || '',
    });
    setFormError('');
    setOpen(true);
  };

  const update = (field) => (event) => setForm((current) => ({ ...current, [field]: event.target.value }));

  const handleSave = async (event) => {
    event?.preventDefault?.();
    setFormError('');
    if (!form.name.trim()) {
      setFormError('Branch name is required.');
      return;
    }
    setSaving(true);
    const payload = {
      name: form.name.trim(),
      branchCode: form.branchCode.trim() || null,
      address: form.address.trim() || null,
      city: form.city.trim() || null,
      state: form.state.trim() || null,
      postalCode: form.postalCode.trim() || null,
      contactNumber: form.contactNumber.trim() || null,
      email: form.email.trim() || null,
    };
    try {
      if (editing) {
        await api.put(`/branches/${editing.id}`, payload);
        toast.success(`${payload.name} updated.`);
      } else {
        const res = await api.post('/branches', payload);
        toast.success(`${payload.name} created with code ${res.data.branchCode}.`);
        await refreshBranches();
        changeBranch(res.data);
      }
      setOpen(false);
      if (editing) await refreshBranches();
      setRefreshTick((tick) => tick + 1);
    } catch (err) {
      setFormError(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const handleArchive = async () => {
    if (!archiveTarget) return;
    const target = archiveTarget;
    setActionSaving(true);
    setDialogError('');
    try {
      await api.patch(`/branches/${target.id}/archive`);
      toast.success(`${target.name} archived. Historical records are preserved.`);
      setArchiveTarget(null);
      setRefreshTick((tick) => tick + 1);
      await refreshBranches();
      if (selectedBranch?.id === target.id) {
        toast.info('TutorFlow switched your active workspace to another branch.');
      }
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setActionSaving(false);
    }
  };

  const handleRestore = async () => {
    if (!restoreTarget) return;
    const target = restoreTarget;
    setActionSaving(true);
    setDialogError('');
    try {
      await api.patch(`/branches/${target.id}/restore`);
      toast.success(`${target.name} restored and available for student assignments.`);
      setRestoreTarget(null);
      setRefreshTick((tick) => tick + 1);
      await refreshBranches();
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setActionSaving(false);
    }
  };

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <PageHeader
        eyebrow={
          <span className="rounded-md border border-indigo-200/50 bg-indigo-50 px-2 py-0.5 text-[11px] font-bold uppercase tracking-wider text-indigo-600">
            Campus management
          </span>
        }
        title="Branches"
        subtitle="Create campuses, track active students, and archive branches without losing history."
        actions={
          <Button icon={Plus} onClick={openCreate}>
            Add branch
          </Button>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}

      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        {[
          { label: 'Active branches', value: activeBranches.length, icon: Building2, tone: 'text-emerald-500' },
          { label: 'Archived', value: archivedBranches.length, icon: Archive, tone: 'text-slate-400' },
          { label: 'Active students', value: totalActiveStudents, icon: Users, tone: 'text-indigo-500' },
          { label: 'Total branches', value: allBranches.length, icon: Hash, tone: 'text-purple-500' },
        ].map(({ label, value, icon: Icon, tone }) => (
          <Card key={label} className="p-4">
            <div className="flex items-center justify-between">
              <span className="text-[10px] font-bold uppercase tracking-wider text-slate-400">{label}</span>
              <Icon className={cn('h-4 w-4', tone)} />
            </div>
            <p className="mt-1.5 text-xl font-black text-slate-900">{value}</p>
          </Card>
        ))}
      </div>

      <Card className="p-4">
        <div className="flex flex-col gap-3 md:flex-row md:items-center md:justify-between">
          <div className="relative w-full md:max-w-xs">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <Input
              placeholder="Search by branch name or code…"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              className="pl-9"
            />
          </div>
          <div className="flex rounded-xl border border-slate-200 bg-slate-50 p-0.5">
            {STATUS_TABS.map((tab) => (
              <button
                key={tab.key}
                type="button"
                onClick={() => setStatusFilter(tab.key)}
                className={cn(
                  'rounded-lg px-3 py-1.5 text-[11px] font-bold transition-all',
                  statusFilter === tab.key
                    ? 'bg-white text-indigo-600 shadow-2xs'
                    : 'text-slate-500 hover:text-slate-800'
                )}
              >
                {tab.label}
              </button>
            ))}
          </div>
        </div>
      </Card>

      {loading ? (
        <LoadingBlock label="Loading branches…" />
      ) : list.length === 0 ? (
        <Card>
          <EmptyState
            icon={Building2}
            title={
              debouncedSearch
                ? 'No branches match your search'
                : statusFilter === 'ARCHIVED'
                  ? 'No archived branches'
                  : 'No branches yet'
            }
            description={
              debouncedSearch
                ? 'Try a different branch name or code.'
                : statusFilter === 'ARCHIVED'
                  ? 'Branches you archive will appear here and can be restored later.'
                  : 'Add a campus to start enrolling students and tracking fees.'
            }
            action={
              debouncedSearch || statusFilter !== 'ACTIVE' ? (
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() => {
                    setSearch('');
                    setStatusFilter('ACTIVE');
                  }}
                >
                  Clear filters
                </Button>
              ) : (
                <Button icon={Plus} size="sm" onClick={openCreate}>
                  Add branch
                </Button>
              )
            }
          />
        </Card>
      ) : (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {list.map((branch) => {
            const archived = isArchived(branch);
            const isSelected = selectedBranch?.id === branch.id;
            return (
              <Card
                key={branch.id}
                className={cn(
                  'flex flex-col',
                  isSelected && 'border-indigo-300 ring-2 ring-indigo-500/10',
                  archived && 'bg-slate-50/60'
                )}
              >
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <h3 className="truncate text-sm font-extrabold tracking-tight text-slate-900">
                        {branch.name}
                      </h3>
                      {isSelected && <Badge tone="indigo">Active workspace</Badge>}
                      {archived && <Badge tone="slate">Archived</Badge>}
                    </div>
                    <div className="mt-1 flex flex-wrap items-center gap-1.5">
                      <span className="inline-flex items-center gap-1 rounded-md border border-slate-200 bg-white px-1.5 py-0.5 text-[9px] font-bold uppercase tracking-wider text-slate-500">
                        <Hash className="h-2.5 w-2.5" />
                        {branch.branchCode || 'No code'}
                      </span>
                      <span className="text-[10px] font-semibold text-slate-400">Branch #{branch.id}</span>
                    </div>
                  </div>
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      title="Edit branch"
                      onClick={() => openEdit(branch)}
                      className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
                    >
                      <Pencil className="h-3.5 w-3.5" />
                    </button>
                    {archived ? (
                      <button
                        type="button"
                        title="Restore branch"
                        onClick={() => {
                          setRestoreTarget(branch);
                          setDialogError('');
                        }}
                        className="rounded-lg p-1.5 text-emerald-500 hover:bg-emerald-50 hover:text-emerald-600"
                      >
                        <RotateCcw className="h-3.5 w-3.5" />
                      </button>
                    ) : (
                      <button
                        type="button"
                        title="Archive branch"
                        onClick={() => {
                          setArchiveTarget(branch);
                          setDialogError('');
                        }}
                        className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600"
                      >
                        <Archive className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                </div>

                <div className="mt-3 space-y-1.5 text-[11px] text-slate-600">
                  <div className="flex items-start gap-1.5">
                    <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                    <span className="font-medium">
                      {branch.address || 'Address not set'}
                      {branch.city || branch.state || branch.postalCode
                        ? ` · ${[branch.city, branch.state, branch.postalCode].filter(Boolean).join(', ')}`
                        : ''}
                    </span>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <Phone className="h-3.5 w-3.5 text-slate-400" />
                    <span className="font-medium">{branch.contactNumber || 'Contact not set'}</span>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <Mail className="h-3.5 w-3.5 text-slate-400" />
                    <span className="truncate font-medium">{branch.email || 'Email not set'}</span>
                  </div>
                </div>

                <div className="mt-4 flex items-end justify-between gap-2 border-t border-slate-100 pt-3">
                  <div>
                    <span className="flex items-center gap-1 text-[9px] font-bold uppercase tracking-wider text-slate-400">
                      <Users className="h-3 w-3" />
                      Active students
                    </span>
                    <p className="mt-0.5 text-xl font-black text-slate-900">
                      {branch.activeStudentCount ?? 0}
                    </p>
                  </div>
                  <div className="text-right">
                    <Badge tone={archived ? 'slate' : 'emerald'}>
                      {archived ? 'Archived' : 'Active'}
                    </Badge>
                    {isSelected && (
                      <p className="mt-1 flex items-center justify-end gap-1 text-[9px] font-bold text-emerald-600">
                        <CheckCircle2 className="h-3 w-3" />
                        Selected
                      </p>
                    )}
                  </div>
                </div>

                <div className="mt-3 flex flex-wrap items-center gap-1.5">
                  <Button
                    variant="secondary"
                    size="sm"
                    icon={Eye}
                    onClick={() => navigate(`/students?branch=${branch.id}`)}
                  >
                    View students
                  </Button>
                  {!archived && !isSelected && (
                    <Button size="sm" onClick={() => changeBranch(branch)}>
                      Switch
                    </Button>
                  )}
                  {archived && !isSelected && (
                    <span className="text-[9.5px] font-medium text-slate-400">
                      Restore to make it selectable.
                    </span>
                  )}
                </div>
              </Card>
            );
          })}
        </div>
      )}

      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title={editing ? 'Edit branch' : 'Add a branch'}
        subtitle={editing ? `Branch #${editing.id}` : 'New campuses start with an empty student registry'}
        maxWidth="max-w-xl"
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleSave} loading={saving}>
              {editing ? 'Save changes' : 'Create branch'}
            </Button>
          </div>
        }
      >
        <form onSubmit={handleSave} className="space-y-4">
          {formError && <ErrorBanner message={formError} onDismiss={() => setFormError('')} />}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field label="Branch name" required>
              <Input required value={form.name} onChange={update('name')} placeholder="Indiranagar Center" />
            </Field>
            <Field label="Branch code" hint="Letters and numbers only · auto-generated when blank">
              <Input
                value={form.branchCode}
                onChange={update('branchCode')}
                placeholder="INDIRANAGAR"
                maxLength={32}
              />
            </Field>
          </div>

          <Field label="Address">
            <Input
              value={form.address}
              onChange={update('address')}
              placeholder="100 Feet Road, Indiranagar"
            />
          </Field>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <Field label="City">
              <Input value={form.city} onChange={update('city')} placeholder="Bengaluru" />
            </Field>
            <Field label="State">
              <Input value={form.state} onChange={update('state')} placeholder="Karnataka" />
            </Field>
            <Field label="PIN code">
              <Input value={form.postalCode} onChange={update('postalCode')} placeholder="560038" maxLength={32} />
            </Field>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field label="Contact number">
              <Input value={form.contactNumber} onChange={update('contactNumber')} placeholder="+91 80 4123 4567" />
            </Field>
            <Field label="Email">
              <Input type="email" value={form.email} onChange={update('email')} placeholder="branch@academy.com" />
            </Field>
          </div>

          {editing && isArchived(editing) && (
            <p className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-[10px] font-medium text-slate-500">
              This branch is archived. Use Restore to make it available for student assignments again.
            </p>
          )}

          <button type="submit" className="hidden" aria-hidden="true" />
        </form>
      </Modal>

      <Modal
        open={Boolean(archiveTarget)}
        onClose={() => setArchiveTarget(null)}
        title="Archive branch"
        subtitle={archiveTarget ? `${archiveTarget.name} · Branch #${archiveTarget.id}` : ''}
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setArchiveTarget(null)}>
              Cancel
            </Button>
            <Button variant="danger" icon={Archive} onClick={handleArchive} loading={actionSaving}>
              Archive branch
            </Button>
          </div>
        }
      >
        {dialogError && <ErrorBanner message={dialogError} onDismiss={() => setDialogError('')} />}
        <div className="space-y-3 text-[11px] leading-relaxed text-slate-600">
          <p>
            <span className="font-bold text-slate-800">{archiveTarget?.name}</span> will be removed from
            active branch selection. Its historical records are preserved, and it can be restored later.
          </p>
          <div className="rounded-xl border border-amber-200 bg-amber-50/70 px-3 py-2 text-[10px] font-semibold text-amber-700">
            A branch must have zero active students before it can be archived. Transfer or withdraw its
            students first. Your academy must also keep at least one active branch.
          </div>
          {archiveTarget && Number(archiveTarget.activeStudentCount || 0) > 0 && (
            <p className="rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-[10px] font-bold text-rose-700">
              {archiveTarget.name} still has {archiveTarget.activeStudentCount} active{' '}
              {Number(archiveTarget.activeStudentCount) === 1 ? 'student' : 'students'}. The backend will
              block this archive until they are moved or withdrawn.
            </p>
          )}
        </div>
      </Modal>

      <Modal
        open={Boolean(restoreTarget)}
        onClose={() => setRestoreTarget(null)}
        title="Restore branch"
        subtitle={restoreTarget ? `${restoreTarget.name} · Branch #${restoreTarget.id}` : ''}
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setRestoreTarget(null)}>
              Cancel
            </Button>
            <Button icon={RotateCcw} onClick={handleRestore} loading={actionSaving}>
              Restore branch
            </Button>
          </div>
        }
      >
        {dialogError && <ErrorBanner message={dialogError} onDismiss={() => setDialogError('')} />}
        <p className="text-[11px] leading-relaxed text-slate-600">
          <span className="font-bold text-slate-800">{restoreTarget?.name}</span> will become available in
          the branch selector and can accept new students again.
        </p>
      </Modal>
    </div>
  );
}

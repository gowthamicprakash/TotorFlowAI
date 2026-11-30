import React, { useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  UserPlus,
  Search,
  Pencil,
  Layers,
  Users,
  Phone,
  UserCheck,
  UserX,
  GraduationCap,
  Eye,
  ArrowRightLeft,
  UserMinus,
  RotateCcw,
  MapPin,
  Mail,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import api from '../services/api';
import NoBranchState from '../components/NoBranchState';
import { useToast } from '../components/Toast';
import {
  Avatar,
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
  Select,
} from '../components/ui';
import { cn, formatDate, getErrorMessage, todayIso } from '../utils/format';

const PAGE_SIZE = 20;

const emptyForm = {
  fullName: '',
  contactNumber: '',
  parentOrGuardianName: '',
  email: '',
  gender: '',
  address: '',
  age: '',
  dateOfBirth: '',
  joiningDate: todayIso(),
  batchId: '',
};

const STATUS_TABS = [
  { key: 'ACTIVE', label: 'Active' },
  { key: 'WITHDRAWN', label: 'Withdrawn' },
  { key: 'ALL', label: 'All' },
];

const normalizeStatusParam = (value) => {
  const normalized = String(value || '').toUpperCase();
  return ['ACTIVE', 'WITHDRAWN', 'ALL'].includes(normalized) ? normalized : 'ACTIVE';
};

const formatDateTime = (value) => {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return date.toLocaleString('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });
};

const isWithdrawn = (student) => student?.status === 'WITHDRAWN' || student?.active === false;

export default function Students() {
  const { selectedBranch, branches } = useApp();
  const toast = useToast();
  const [searchParams, setSearchParams] = useSearchParams();

  const branchParam = searchParams.get('branch');
  const batchParam = searchParams.get('batch');

  const [search, setSearch] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState(() => normalizeStatusParam(searchParams.get('status')));
  const [branchScope, setBranchScope] = useState(() =>
    branchParam || (selectedBranch ? String(selectedBranch.id) : 'all')
  );
  const [page, setPage] = useState(0);

  const [students, setStudents] = useState([]);
  const [pageInfo, setPageInfo] = useState({ page: 0, size: PAGE_SIZE, totalElements: 0, totalPages: 0 });
  const [counts, setCounts] = useState({ active: 0, withdrawn: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [refreshTick, setRefreshTick] = useState(0);

  const [scopeMeta, setScopeMeta] = useState(null);
  const [batchMeta, setBatchMeta] = useState(null);

  const [viewing, setViewing] = useState(null);
  const [history, setHistory] = useState([]);
  const [detailLoading, setDetailLoading] = useState(false);

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [formBranch, setFormBranch] = useState(null);
  const [formBatches, setFormBatches] = useState([]);
  const [form, setForm] = useState(emptyForm);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState('');

  const [assigning, setAssigning] = useState(null);
  const [assignBatches, setAssignBatches] = useState([]);
  const [assignBatchId, setAssignBatchId] = useState('');
  const [assignSaving, setAssignSaving] = useState(false);

  const [withdrawing, setWithdrawing] = useState(null);
  const [withdrawReason, setWithdrawReason] = useState('');
  const [withdrawSaving, setWithdrawSaving] = useState(false);

  const [restoring, setRestoring] = useState(null);
  const [restoreBranchId, setRestoreBranchId] = useState('');
  const [restoreSaving, setRestoreSaving] = useState(false);

  const [transferring, setTransferring] = useState(null);
  const [destinationBranchId, setDestinationBranchId] = useState('');
  const [transferReason, setTransferReason] = useState('');
  const [transferSaving, setTransferSaving] = useState(false);

  const [dialogError, setDialogError] = useState('');

  const scopeId = branchScope === 'all' ? null : Number(branchScope) || null;
  const resolvedBranchId = batchParam ? selectedBranch?.id ?? null : scopeId;

  useEffect(() => {
    if (branchParam) {
      setBranchScope(String(branchParam));
      setPage(0);
    }
  }, [branchParam]);

  useEffect(() => {
    if (branchParam) return;
    if (selectedBranch) {
      setBranchScope(String(selectedBranch.id));
      setPage(0);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedBranch?.id]);

  useEffect(() => {
    setStatusFilter(normalizeStatusParam(searchParams.get('status')));
    setPage(0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams.get('status')]);

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearch(search.trim());
      setPage(0);
    }, 350);
    return () => clearTimeout(timer);
  }, [search]);

  useEffect(() => {
    if (searchParams.get('new') === '1') {
      openCreate();
      const next = new URLSearchParams(searchParams);
      next.delete('new');
      setSearchParams(next, { replace: true });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams]);

  const scopeInfo = useMemo(() => {
    if (!scopeId) return null;
    return branches.find((branch) => branch.id === scopeId)
      || (scopeMeta && scopeMeta.id === scopeId ? scopeMeta : null);
  }, [branches, scopeId, scopeMeta]);

  const scopeArchived = scopeInfo?.status === 'ARCHIVED';
  const addBranch = scopeArchived ? null : scopeInfo || selectedBranch;
  const scopeLabel = branchScope === 'all'
    ? 'All branches'
    : `${scopeInfo?.name || selectedBranch?.name || 'Branch'}${scopeArchived ? ' (archived)' : ''}`;

  useEffect(() => {
    if (!scopeId) {
      setScopeMeta(null);
      return undefined;
    }
    if (branches.some((branch) => branch.id === scopeId)) {
      setScopeMeta(null);
      return undefined;
    }
    let active = true;
    api
      .get(`/branches/${scopeId}`)
      .then((res) => {
        if (active) setScopeMeta(res.data);
      })
      .catch(() => {
        if (active) setScopeMeta(null);
      });
    return () => {
      active = false;
    };
  }, [scopeId, branches]);

  useEffect(() => {
    if (!batchParam || !selectedBranch) {
      setBatchMeta(null);
      return undefined;
    }
    let active = true;
    api
      .get(`/batches?branchId=${selectedBranch.id}`)
      .then((res) => {
        if (active) {
          setBatchMeta((res.data || []).find((batch) => String(batch.id) === String(batchParam)) || null);
        }
      })
      .catch(() => {
        if (active) setBatchMeta(null);
      });
    return () => {
      active = false;
    };
  }, [batchParam, selectedBranch?.id]);

  useEffect(() => {
    let active = true;
    const load = async () => {
      setLoading(true);
      setError('');
      try {
        if (batchParam) {
          const params = new URLSearchParams({ batchId: batchParam, status: statusFilter });
          if (debouncedSearch) params.set('search', debouncedSearch);
          const res = await api.get(`/students?${params.toString()}`);
          if (!active) return;
          const list = res.data || [];
          setStudents(list);
          setPageInfo({ page: 0, size: list.length || PAGE_SIZE, totalElements: list.length, totalPages: 1 });
        } else {
          const params = new URLSearchParams({
            page: String(page),
            size: String(PAGE_SIZE),
            status: statusFilter,
          });
          if (resolvedBranchId) params.set('branchId', String(resolvedBranchId));
          if (debouncedSearch) params.set('search', debouncedSearch);
          const res = await api.get(`/students/page?${params.toString()}`);
          if (!active) return;
          const data = res.data || {};
          setStudents(data.content || []);
          setPageInfo({
            page: data.page ?? page,
            size: data.size ?? PAGE_SIZE,
            totalElements: data.totalElements ?? 0,
            totalPages: data.totalPages ?? 0,
          });
        }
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
  }, [batchParam, resolvedBranchId, statusFilter, debouncedSearch, page, refreshTick]);

  useEffect(() => {
    if (batchParam) return undefined;
    let active = true;
    const params = new URLSearchParams({ size: '1' });
    if (scopeId) params.set('branchId', String(scopeId));
    const base = params.toString();
    Promise.all([
      api.get(`/students/page?${base}&status=ACTIVE`),
      api.get(`/students/page?${base}&status=WITHDRAWN`),
    ])
      .then(([activeRes, withdrawnRes]) => {
        if (active) {
          setCounts({
            active: activeRes.data?.totalElements || 0,
            withdrawn: withdrawnRes.data?.totalElements || 0,
          });
        }
      })
      .catch(() => {
        if (active) setCounts({ active: 0, withdrawn: 0 });
      });
    return () => {
      active = false;
    };
  }, [scopeId, batchParam, refreshTick]);

  const reload = () => setRefreshTick((tick) => tick + 1);

  const batchActiveCount = students.filter((student) => !isWithdrawn(student)).length;
  const batchWithdrawnCount = students.length - batchActiveCount;
  const activeCount = batchParam ? batchActiveCount : counts.active;
  const withdrawnCount = batchParam ? batchWithdrawnCount : counts.withdrawn;
  const totalCount = activeCount + withdrawnCount;

  const changeStatus = (key) => {
    setStatusFilter(key);
    setPage(0);
    const next = new URLSearchParams(searchParams);
    if (key === 'ACTIVE') next.delete('status');
    else next.set('status', key.toLowerCase());
    setSearchParams(next, { replace: true });
  };

  const changeScope = (value) => {
    setBranchScope(value);
    setPage(0);
  };

  const clearBatch = () => {
    const next = new URLSearchParams(searchParams);
    next.delete('batch');
    setSearchParams(next, { replace: true });
    setPage(0);
  };

  const update = (field) => (event) => setForm((current) => ({ ...current, [field]: event.target.value }));

  const loadBatchesFor = async (branchId) => {
    try {
      const res = await api.get(`/batches?branchId=${branchId}`);
      return res.data || [];
    } catch {
      return [];
    }
  };

  function openCreate() {
    const target = scopeArchived ? null : scopeInfo || selectedBranch;
    if (!target) {
      toast.error('Choose an active branch before adding a student.');
      return;
    }
    setEditing(null);
    setFormBranch(target);
    setForm({ ...emptyForm, joiningDate: todayIso() });
    setFormBatches([]);
    setFormError('');
    setFormOpen(true);
    loadBatchesFor(target.id).then(setFormBatches);
  }

  const openEdit = (student) => {
    const branch = branches.find((item) => item.id === student.branchId)
      || { id: student.branchId, name: student.branchName || 'Branch' };
    setEditing(student);
    setFormBranch(branch);
    setForm({
      fullName: student.fullName || '',
      contactNumber: student.contactNumber || '',
      parentOrGuardianName: student.parentOrGuardianName || '',
      email: student.email || '',
      gender: student.gender || '',
      address: student.address || '',
      age: student.age ?? '',
      dateOfBirth: student.dateOfBirth || '',
      joiningDate: student.joiningDate || '',
      batchId: student.batchId ? String(student.batchId) : '',
    });
    setFormBatches([]);
    setFormError('');
    setFormOpen(true);
    loadBatchesFor(student.branchId).then(setFormBatches);
  };

  const handleSave = async (event) => {
    event?.preventDefault?.();
    setFormError('');
    if (!form.fullName.trim() || !form.contactNumber.trim()) {
      setFormError('Student name and contact number are required.');
      return;
    }
    if (!editing && !formBranch) {
      setFormError('Choose an active branch first.');
      return;
    }
    setSaving(true);
    const payload = {
      branchId: editing ? editing.branchId : formBranch.id,
      fullName: form.fullName.trim(),
      contactNumber: form.contactNumber.trim(),
      parentOrGuardianName: form.parentOrGuardianName.trim() || null,
      email: form.email.trim() || null,
      gender: form.gender || null,
      address: form.address.trim() || null,
      age: form.age === '' ? null : Number(form.age),
      dateOfBirth: form.dateOfBirth || null,
      joiningDate: form.joiningDate || null,
      batchId: form.batchId ? Number(form.batchId) : null,
      status: editing ? editing.status : 'ACTIVE',
    };
    try {
      if (editing) {
        await api.put(`/students/${editing.id}`, payload);
        toast.success(`${payload.fullName} updated.`);
      } else {
        await api.post('/students', payload);
        toast.success(`${payload.fullName} added to ${formBranch.name}.`);
      }
      setFormOpen(false);
      reload();
    } catch (err) {
      setFormError(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const openAssign = async (student) => {
    setAssigning(student);
    setAssignBatchId(student.batchId ? String(student.batchId) : '');
    setDialogError('');
    setAssignBatches([]);
    const list = await loadBatchesFor(student.branchId);
    setAssignBatches(list);
  };

  const handleAssign = async () => {
    if (!assignBatchId) {
      setDialogError('Select a batch first.');
      return;
    }
    setAssignSaving(true);
    setDialogError('');
    try {
      await api.put(`/students/${assigning.id}/assign-batch/${assignBatchId}`);
      toast.success(`${assigning.fullName} assigned to a batch.`);
      setAssigning(null);
      reload();
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setAssignSaving(false);
    }
  };

  const openWithdraw = (student) => {
    setWithdrawing(student);
    setWithdrawReason('');
    setDialogError('');
  };

  const handleWithdraw = async () => {
    setWithdrawSaving(true);
    setDialogError('');
    try {
      await api.patch(`/students/${withdrawing.id}/withdraw`, {
        reason: withdrawReason.trim() || null,
      });
      toast.success(`${withdrawing.fullName} withdrawn. The record is kept in withdrawn students.`);
      setWithdrawing(null);
      setViewing(null);
      reload();
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setWithdrawSaving(false);
    }
  };

  const openRestore = (student) => {
    const originalActive = branches.some((branch) => branch.id === student.branchId);
    setRestoring(student);
    setRestoreBranchId(
      String(originalActive ? student.branchId : selectedBranch?.id ?? branches[0]?.id ?? '')
    );
    setDialogError('');
  };

  const handleRestore = async () => {
    if (!restoreBranchId) {
      setDialogError('Choose an active branch to restore this student into.');
      return;
    }
    setRestoreSaving(true);
    setDialogError('');
    try {
      await api.patch(`/students/${restoring.id}/restore`, { branchId: Number(restoreBranchId) });
      toast.success(`${restoring.fullName} restored.`);
      setRestoring(null);
      setViewing(null);
      reload();
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setRestoreSaving(false);
    }
  };

  const transferTargets = branches.filter((branch) => branch.id !== transferring?.branchId);

  const openTransfer = (student) => {
    setTransferring(student);
    setDestinationBranchId('');
    setTransferReason('');
    setDialogError('');
  };

  const handleTransfer = async () => {
    if (!destinationBranchId) {
      setDialogError('Choose a destination branch.');
      return;
    }
    setTransferSaving(true);
    setDialogError('');
    try {
      await api.patch(`/students/${transferring.id}/transfer`, {
        destinationBranchId: Number(destinationBranchId),
        reason: transferReason.trim() || null,
      });
      const target = branches.find((branch) => branch.id === Number(destinationBranchId));
      toast.success(`${transferring.fullName} moved${target ? ` to ${target.name}` : ''}.`);
      setTransferring(null);
      setViewing(null);
      reload();
    } catch (err) {
      setDialogError(getErrorMessage(err));
    } finally {
      setTransferSaving(false);
    }
  };

  const openDetails = async (student) => {
    setViewing(student);
    setHistory([]);
    setDetailLoading(true);
    try {
      const [studentRes, historyRes] = await Promise.all([
        api.get(`/students/${student.id}`),
        api.get(`/students/${student.id}/transfers`),
      ]);
      setViewing(studentRes.data);
      setHistory(historyRes.data || []);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setDetailLoading(false);
    }
  };

  if (!selectedBranch && !scopeId && !batchParam) return <NoBranchState />;

  const showingFrom = pageInfo.totalElements === 0 ? 0 : pageInfo.page * pageInfo.size + 1;
  const showingTo = pageInfo.totalElements === 0 ? 0 : pageInfo.page * pageInfo.size + students.length;
  const emptyScope = batchParam
    ? 'this batch'
    : branchScope === 'all'
      ? 'your academy'
      : scopeInfo?.name || selectedBranch?.name || 'this branch';
  const emptyRegistry = activeCount + withdrawnCount === 0;

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <PageHeader
        eyebrow={
          <span className="rounded-md border border-indigo-200/50 bg-indigo-50 px-2 py-0.5 text-[11px] font-bold uppercase tracking-wider text-indigo-600">
            Student lifecycle
          </span>
        }
        title="Students"
        subtitle={`${scopeLabel} · ${activeCount} active, ${withdrawnCount} withdrawn`}
        actions={
          <Button
            icon={UserPlus}
            onClick={openCreate}
            disabled={!addBranch}
            title={!addBranch ? 'Restore this branch or choose an active branch first' : undefined}
          >
            Add student
          </Button>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}

      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        {[
          { label: 'Active students', value: activeCount, icon: UserCheck, tone: 'text-emerald-500' },
          { label: 'Withdrawn', value: withdrawnCount, icon: UserX, tone: 'text-rose-500' },
          { label: 'Total records', value: totalCount, icon: Users, tone: 'text-indigo-500' },
          {
            label: 'Matching results',
            value: pageInfo.totalElements,
            icon: GraduationCap,
            tone: 'text-amber-500',
          },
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

      <Card className="p-0">
        <div className="flex flex-col gap-3 border-b border-slate-100 p-4 xl:flex-row xl:items-center xl:justify-between">
          <div className="flex flex-1 flex-col gap-3 sm:flex-row sm:items-center">
            <div className="relative w-full sm:max-w-xs">
              <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
              <Input
                placeholder="Search name, contact, email or ID…"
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
                  onClick={() => changeStatus(tab.key)}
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
          <div className="flex flex-wrap items-center gap-2">
            {batchParam && (
              <span className="flex items-center gap-1.5 rounded-full border border-indigo-200 bg-indigo-50 px-2.5 py-1 text-[10px] font-bold text-indigo-700">
                Batch: {batchMeta?.name || `#${batchParam}`}
                <button type="button" onClick={clearBatch} className="rounded p-0.5 hover:bg-indigo-100">
                  <X className="h-3 w-3" />
                </button>
              </span>
            )}
            {!batchParam && (
              <Select value={branchScope} onChange={(event) => changeScope(event.target.value)} className="w-auto">
                <option value="all">All branches</option>
                {branches.map((branch) => (
                  <option key={branch.id} value={branch.id}>
                    {branch.name}
                    {branch.id === selectedBranch?.id ? ' (current)' : ''}
                  </option>
                ))}
                {scopeInfo && !branches.some((branch) => branch.id === scopeInfo.id) && (
                  <option value={scopeInfo.id}>{scopeInfo.name} (archived)</option>
                )}
              </Select>
            )}
          </div>
        </div>

        {loading ? (
          <LoadingBlock label="Loading students…" />
        ) : students.length === 0 ? (
          <div className="p-6">
            <EmptyState
              icon={Users}
              title={
                debouncedSearch
                  ? 'No students match your search'
                  : emptyRegistry
                    ? 'No students yet'
                    : statusFilter === 'WITHDRAWN'
                      ? 'No withdrawn students'
                      : 'No active students'
              }
              description={
                debouncedSearch
                  ? `Try another search or a different branch scope for ${emptyScope}.`
                  : emptyRegistry
                    ? `Add your first student to ${emptyScope}. Name and contact number are all you need.`
                    : statusFilter === 'WITHDRAWN'
                      ? `Students you withdraw from ${emptyScope} will appear here so you can restore them later.`
                      : `Every record in ${emptyScope} is currently withdrawn. Open the Withdrawn tab to review or restore them.`
              }
              action={
                debouncedSearch || (!emptyRegistry && statusFilter !== 'ALL') ? (
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => {
                      setSearch('');
                      changeStatus('ALL');
                      changeScope('all');
                    }}
                  >
                    Clear filters
                  </Button>
                ) : (
                  addBranch && (
                    <Button icon={UserPlus} size="sm" onClick={openCreate}>
                      Add student
                    </Button>
                  )
                )
              }
            />
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[1040px] text-left">
              <thead>
                <tr className="border-b border-slate-100 text-[10px] font-bold uppercase tracking-wider text-slate-400">
                  <th className="px-4 py-3">Student</th>
                  <th className="px-4 py-3">Contact</th>
                  <th className="px-4 py-3">Branch</th>
                  <th className="px-4 py-3">Batch</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {students.map((student) => {
                  const withdrawn = isWithdrawn(student);
                  return (
                    <tr key={student.id} className="text-xs transition-colors hover:bg-slate-50/70">
                      <td className="px-4 py-3">
                        <div className="flex items-center gap-2.5">
                          <Avatar name={student.fullName} />
                          <div className="min-w-0">
                            <button
                              type="button"
                              onClick={() => openDetails(student)}
                              className="block max-w-[220px] truncate text-left font-bold text-slate-900 hover:text-indigo-600"
                            >
                              {student.fullName}
                            </button>
                            <p className="max-w-[220px] truncate text-[10px] text-slate-400">
                              {student.email
                                || (student.parentOrGuardianName
                                  ? `Guardian: ${student.parentOrGuardianName}`
                                  : student.gender
                                    ? student.gender
                                    : 'Profile not complete')}
                            </p>
                          </div>
                        </div>
                      </td>
                      <td className="px-4 py-3">
                        <span className="flex items-center gap-1.5 font-medium text-slate-600">
                          <Phone className="h-3 w-3 text-slate-400" />
                          {student.contactNumber}
                        </span>
                      </td>
                      <td className="px-4 py-3">
                        <span className="inline-flex rounded-md border border-slate-200 bg-slate-50 px-2 py-0.5 text-[10px] font-bold text-slate-600">
                          {student.branchName || '—'}
                        </span>
                      </td>
                      <td className="px-4 py-3">
                        {student.batchName ? (
                          <Badge tone="indigo">{student.batchName}</Badge>
                        ) : (
                          <span className="text-[10px] font-semibold text-amber-600">Unassigned</span>
                        )}
                      </td>
                      <td className="px-4 py-3">
                        <Badge tone={withdrawn ? 'rose' : 'emerald'}>{withdrawn ? 'Withdrawn' : 'Active'}</Badge>
                        {withdrawn && (
                          <p className="mt-1 max-w-[160px] truncate text-[9px] font-medium text-slate-400">
                            {student.withdrawnAt ? formatDateTime(student.withdrawnAt) : 'Date not recorded'}
                          </p>
                        )}
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex items-center justify-end gap-1">
                          <button
                            type="button"
                            title="View details"
                            onClick={() => openDetails(student)}
                            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
                          >
                            <Eye className="h-3.5 w-3.5" />
                          </button>
                          {!withdrawn && (
                            <button
                              type="button"
                              title="Assign batch"
                              onClick={() => openAssign(student)}
                              className="rounded-lg p-1.5 text-slate-400 hover:bg-indigo-50 hover:text-indigo-600"
                            >
                              <Layers className="h-3.5 w-3.5" />
                            </button>
                          )}
                          <button
                            type="button"
                            title="Edit student"
                            onClick={() => openEdit(student)}
                            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
                          >
                            <Pencil className="h-3.5 w-3.5" />
                          </button>
                          {!withdrawn && (
                            <button
                              type="button"
                              title={branches.length > 1 ? 'Change branch' : 'Add another branch to transfer students'}
                              onClick={() => openTransfer(student)}
                              disabled={branches.length < 2}
                              className="rounded-lg p-1.5 text-slate-400 hover:bg-indigo-50 hover:text-indigo-600 disabled:cursor-not-allowed disabled:opacity-40"
                            >
                              <ArrowRightLeft className="h-3.5 w-3.5" />
                            </button>
                          )}
                          {withdrawn ? (
                            <button
                              type="button"
                              title="Restore student"
                              onClick={() => openRestore(student)}
                              className="rounded-lg p-1.5 text-emerald-500 hover:bg-emerald-50 hover:text-emerald-600"
                            >
                              <RotateCcw className="h-3.5 w-3.5" />
                            </button>
                          ) : (
                            <button
                              type="button"
                              title="Withdraw student"
                              onClick={() => openWithdraw(student)}
                              className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600"
                            >
                              <UserMinus className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}

        {!loading && students.length > 0 && pageInfo.totalPages > 1 && (
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 px-4 py-3">
            <span className="text-[10px] font-semibold text-slate-400">
              Showing {showingFrom}–{showingTo} of {pageInfo.totalElements}
            </span>
            <div className="flex items-center gap-1.5">
              <Button
                variant="secondary"
                size="sm"
                disabled={pageInfo.page <= 0}
                onClick={() => setPage((current) => Math.max(0, current - 1))}
              >
                Previous
              </Button>
              <span className="px-1 text-[10px] font-bold text-slate-500">
                Page {pageInfo.page + 1} of {pageInfo.totalPages}
              </span>
              <Button
                variant="secondary"
                size="sm"
                disabled={pageInfo.page + 1 >= pageInfo.totalPages}
                onClick={() => setPage((current) => current + 1)}
              >
                Next
              </Button>
            </div>
          </div>
        )}
      </Card>

      <Modal
        open={Boolean(viewing)}
        onClose={() => setViewing(null)}
        title="Student details"
        subtitle={viewing ? `${viewing.fullName} · ${viewing.branchName || 'Branch'}` : ''}
        maxWidth="max-w-2xl"
        footer={
          viewing ? (
            <div className="flex flex-wrap justify-end gap-2">
              <Button variant="secondary" onClick={() => setViewing(null)}>
                Close
              </Button>
              <Button
                variant="secondary"
                icon={Pencil}
                onClick={() => {
                  const student = viewing;
                  setViewing(null);
                  openEdit(student);
                }}
              >
                Edit
              </Button>
              {isWithdrawn(viewing) ? (
                <Button
                  icon={RotateCcw}
                  onClick={() => {
                    const student = viewing;
                    setViewing(null);
                    openRestore(student);
                  }}
                >
                  Restore student
                </Button>
              ) : (
                <Button
                  icon={ArrowRightLeft}
                  disabled={branches.length < 2}
                  onClick={() => {
                    const student = viewing;
                    setViewing(null);
                    openTransfer(student);
                  }}
                >
                  Change branch
                </Button>
              )}
            </div>
          ) : null
        }
      >
        {detailLoading || !viewing ? (
          <LoadingBlock label="Loading student…" />
        ) : (
          <div className="space-y-4">
            <div className="flex items-center justify-between gap-3 rounded-xl border border-slate-200 bg-slate-50/70 p-3">
              <div className="flex items-center gap-3">
                <Avatar name={viewing.fullName} className="h-11 w-11 text-xs" />
                <div className="min-w-0">
                  <p className="truncate text-sm font-bold text-slate-900">{viewing.fullName}</p>
                  <p className="text-[10px] font-medium text-slate-400">Record #{viewing.id}</p>
                </div>
              </div>
              <div className="flex items-center gap-1.5">
                <Badge tone={isWithdrawn(viewing) ? 'rose' : 'emerald'}>
                  {isWithdrawn(viewing) ? 'Withdrawn' : 'Active'}
                </Badge>
                <Badge tone="indigo">{viewing.batchName || 'No batch'}</Badge>
              </div>
            </div>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {[
                { icon: Phone, label: 'Contact number', value: viewing.contactNumber },
                { icon: Mail, label: 'Email', value: viewing.email || 'Not set' },
                { icon: Users, label: 'Parent / guardian', value: viewing.parentOrGuardianName || 'Not set' },
                {
                  icon: GraduationCap,
                  label: 'Age / date of birth',
                  value: [viewing.age ? `${viewing.age} years` : null, viewing.dateOfBirth ? formatDate(viewing.dateOfBirth) : null]
                    .filter(Boolean)
                    .join(' · ') || 'Not set',
                },
                { icon: MapPin, label: 'Branch', value: `${viewing.branchName || '—'}${viewing.batchName ? ` · ${viewing.batchName}` : ''}` },
                {
                  icon: UserCheck,
                  label: 'Joined',
                  value: viewing.joiningDate ? formatDate(viewing.joiningDate) : 'Not set',
                },
              ].map(({ icon: Icon, label, value }) => (
                <div key={label} className="rounded-xl border border-slate-100 bg-white p-3">
                  <p className="flex items-center gap-1 text-[9px] font-bold uppercase tracking-wider text-slate-400">
                    <Icon className="h-3 w-3" />
                    {label}
                  </p>
                  <p className="mt-1 text-[11px] font-semibold text-slate-700">{value}</p>
                </div>
              ))}
            </div>

            <div className="rounded-xl border border-slate-100 bg-white p-3">
              <p className="text-[9px] font-bold uppercase tracking-wider text-slate-400">Address</p>
              <p className="mt-1 text-[11px] font-semibold text-slate-700">{viewing.address || 'Not set'}</p>
            </div>

            {isWithdrawn(viewing) && (
              <div className="rounded-xl border border-rose-200 bg-rose-50/60 p-3">
                <p className="text-[9px] font-bold uppercase tracking-wider text-rose-500">Withdrawal</p>
                <p className="mt-1 text-[11px] font-semibold text-rose-700">
                  {viewing.withdrawnAt ? formatDateTime(viewing.withdrawnAt) : 'Date not recorded'}
                  {viewing.withdrawalReason ? ` · ${viewing.withdrawalReason}` : ''}
                </p>
              </div>
            )}

            <div className="rounded-xl border border-slate-100 bg-white">
              <div className="flex items-center justify-between border-b border-slate-100 px-3 py-2">
                <p className="flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-wider text-slate-400">
                  <ArrowRightLeft className="h-3 w-3" />
                  Branch transfer history
                </p>
                <Badge tone="slate">{history.length}</Badge>
              </div>
              {history.length === 0 ? (
                <p className="px-3 py-4 text-[10px] text-slate-400">
                  No branch transfers recorded for this student.
                </p>
              ) : (
                <div className="divide-y divide-slate-100">
                  {history.map((entry) => (
                    <div key={entry.id} className="px-3 py-2.5">
                      <p className="flex items-center gap-1 text-[11px] font-bold text-slate-800">
                        {entry.previousBranchName || 'Not set'}
                        <ArrowRightLeft className="h-3 w-3 text-slate-400" />
                        {entry.newBranchName}
                      </p>
                      <p className="mt-0.5 text-[9.5px] text-slate-400">
                        {formatDateTime(entry.transferDate)}
                        {entry.performedBy ? ` · by ${entry.performedBy}` : ''}
                      </p>
                      {entry.reason && (
                        <p className="mt-0.5 text-[9.5px] font-medium text-slate-500">Reason: {entry.reason}</p>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </Modal>

      <Modal
        open={formOpen}
        onClose={() => setFormOpen(false)}
        title={editing ? 'Edit student' : 'Add a new student'}
        subtitle={`${formBranch?.name || 'Branch'} · ${editing ? 'Update student details' : 'Name and contact number are required'}`}
        maxWidth="max-w-2xl"
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setFormOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleSave} loading={saving}>
              {editing ? 'Save changes' : 'Add student'}
            </Button>
          </div>
        }
      >
        <form onSubmit={handleSave} className="space-y-4">
          {formError && <ErrorBanner message={formError} onDismiss={() => setFormError('')} />}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field label="Student name" required>
              <Input required value={form.fullName} onChange={update('fullName')} placeholder="Rahul Verma" />
            </Field>
            <Field label="Contact number" required hint="7 to 15 digits">
              <Input
                required
                value={form.contactNumber}
                onChange={update('contactNumber')}
                placeholder="+91 98765 43210"
              />
            </Field>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field label="Parent / guardian">
              <Input
                value={form.parentOrGuardianName}
                onChange={update('parentOrGuardianName')}
                placeholder="Optional"
              />
            </Field>
            <Field label="Email">
              <Input type="email" value={form.email} onChange={update('email')} placeholder="Optional" />
            </Field>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field label="Gender">
              <Select value={form.gender} onChange={update('gender')}>
                <option value="">Not specified</option>
                <option value="FEMALE">Female</option>
                <option value="MALE">Male</option>
                <option value="OTHER">Other</option>
              </Select>
            </Field>
            <Field label="Batch">
              <Select value={form.batchId} onChange={update('batchId')}>
                <option value="">Not assigned yet</option>
                {formBatches.map((batch) => (
                  <option key={batch.id} value={batch.id}>
                    {batch.name}
                    {batch.maxCapacity ? ` · ${batch.studentCount}/${batch.maxCapacity}` : ''}
                  </option>
                ))}
              </Select>
            </Field>
          </div>

          <Field label="Address">
            <Input value={form.address} onChange={update('address')} placeholder="Optional" />
          </Field>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <Field label="Age">
              <Input type="number" min="1" max="120" value={form.age} onChange={update('age')} placeholder="Optional" />
            </Field>
            <Field label="Date of birth">
              <Input type="date" value={form.dateOfBirth} onChange={update('dateOfBirth')} />
            </Field>
            <Field label="Joining date">
              <Input type="date" value={form.joiningDate} onChange={update('joiningDate')} />
            </Field>
          </div>

          {editing && (
            <p className="rounded-lg bg-slate-50 px-3 py-2 text-[10px] font-medium text-slate-500">
              To move this student to another branch, use the Change branch action.
            </p>
          )}

          <button type="submit" className="hidden" aria-hidden="true" />
        </form>
      </Modal>

      <Modal
        open={Boolean(assigning)}
        onClose={() => setAssigning(null)}
        title="Assign to batch"
        subtitle={assigning ? `${assigning.fullName} · ${assigning.branchName || 'Branch'}` : ''}
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setAssigning(null)}>
              Cancel
            </Button>
            <Button onClick={handleAssign} loading={assignSaving} disabled={!assignBatchId}>
              Assign batch
            </Button>
          </div>
        }
      >
        {dialogError && <ErrorBanner message={dialogError} onDismiss={() => setDialogError('')} />}
        <Field label="Batch" required>
          <Select value={assignBatchId} onChange={(event) => setAssignBatchId(event.target.value)}>
            <option value="">Select a batch</option>
            {assignBatches.map((batch) => (
              <option key={batch.id} value={batch.id}>
                {batch.name} {batch.maxCapacity ? `· ${batch.studentCount}/${batch.maxCapacity}` : ''}
              </option>
            ))}
          </Select>
        </Field>
      </Modal>

      <Modal
        open={Boolean(withdrawing)}
        onClose={() => setWithdrawing(null)}
        title="Withdraw student"
        subtitle={withdrawing ? `${withdrawing.fullName} · ${withdrawing.branchName || 'Branch'}` : ''}
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setWithdrawing(null)}>
              Cancel
            </Button>
            <Button variant="danger" icon={UserMinus} onClick={handleWithdraw} loading={withdrawSaving}>
              Withdraw student
            </Button>
          </div>
        }
      >
        {dialogError && <ErrorBanner message={dialogError} onDismiss={() => setDialogError('')} />}
        <div className="space-y-4">
          <div className="rounded-xl border border-rose-200 bg-rose-50/60 p-3 text-[11px] font-medium text-rose-700">
            The student will be removed from active operations but the record and history stay available
            in the withdrawn students view. This can be reversed with Restore.
          </div>
          <Field label="Reason (optional)">
            <Input
              value={withdrawReason}
              onChange={(event) => setWithdrawReason(event.target.value)}
              placeholder="Moved city, completed course…"
              maxLength={500}
            />
          </Field>
        </div>
      </Modal>

      <Modal
        open={Boolean(restoring)}
        onClose={() => setRestoring(null)}
        title="Restore student"
        subtitle={restoring ? `${restoring.fullName} · currently withdrawn` : ''}
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setRestoring(null)}>
              Cancel
            </Button>
            <Button icon={RotateCcw} onClick={handleRestore} loading={restoreSaving} disabled={!restoreBranchId}>
              Restore student
            </Button>
          </div>
        }
      >
        {dialogError && <ErrorBanner message={dialogError} onDismiss={() => setDialogError('')} />}
        <div className="space-y-4">
          <p className="text-[11px] font-medium text-slate-600">
            Restoring makes the student active again. Choose the active branch they should join.
          </p>
          {restoring && !branches.some((branch) => branch.id === restoring.branchId) && (
            <div className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-[10px] font-semibold text-amber-700">
              {restoring.fullName}&apos;s original branch ({restoring.branchName || 'unknown'}) is archived.
              Select another active branch.
            </div>
          )}
          <Field label="Restore into branch" required>
            <Select value={restoreBranchId} onChange={(event) => setRestoreBranchId(event.target.value)}>
              <option value="">Select an active branch</option>
              {branches.map((branch) => (
                <option key={branch.id} value={branch.id}>
                  {branch.name}
                  {branch.id === restoring?.branchId ? ' (original)' : ''}
                </option>
              ))}
            </Select>
          </Field>
        </div>
      </Modal>

      <Modal
        open={Boolean(transferring)}
        onClose={() => setTransferring(null)}
        title="Change branch"
        subtitle={transferring ? `${transferring.fullName} · currently in ${transferring.branchName || 'branch'}` : ''}
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setTransferring(null)}>
              Cancel
            </Button>
            <Button
              icon={ArrowRightLeft}
              onClick={handleTransfer}
              loading={transferSaving}
              disabled={!destinationBranchId}
            >
              Transfer student
            </Button>
          </div>
        }
      >
        {dialogError && <ErrorBanner message={dialogError} onDismiss={() => setDialogError('')} />}
        <div className="space-y-4">
          <p className="text-[11px] font-medium text-slate-600">
            The transfer is recorded in the student&apos;s history. The student&apos;s batch assignment is
            cleared so they can be placed in a batch at the new branch.
          </p>
          <Field label="Destination branch" required>
            <Select
              value={destinationBranchId}
              onChange={(event) => setDestinationBranchId(event.target.value)}
            >
              <option value="">Select an active branch</option>
              {transferTargets.map((branch) => (
                <option key={branch.id} value={branch.id}>
                  {branch.name}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Reason (optional)">
            <Input
              value={transferReason}
              onChange={(event) => setTransferReason(event.target.value)}
              placeholder="Family relocation, timetable change…"
              maxLength={500}
            />
          </Field>
        </div>
      </Modal>
    </div>
  );
}

import React from 'react';
import { Link } from 'react-router-dom';
import {
  Sparkles,
  CheckCircle2,
  Users,
  CalendarDays,
  Wallet,
  Clock,
  ArrowRight,
  AlertCircle,
  Mic,
  CreditCard,
  MapPin,
  Wrench,
  Building2,
  ArrowRightLeft,
  RotateCcw,
  UserMinus,
  Pencil,
  Hash,
} from 'lucide-react';
import { Avatar, Badge } from './ui';
import {
  cn,
  formatCurrency,
  formatDate,
  formatTimeRange,
  initialsOf,
} from '../utils/format';

const KIND_LABELS = {
  student: 'Student registry',
  overview: 'Branch overview',
  fees: 'Fee ledger query',
  schedule: 'Schedule sync',
  students: 'Student lookup',
  batches: 'Batch engine',
  attendance: 'Attendance ledger',
  payment: 'Payment recorded',
  branch: 'Branch workspace',
  branches: 'Branch registry',
  transferBulk: 'Bulk transfer',
  error: 'Action failed',
};

const OUTCOME_LABELS = {
  INFO: { label: 'Info', className: 'bg-slate-100 text-slate-600' },
  CLARIFICATION: { label: 'Clarifying', className: 'bg-indigo-50 text-indigo-600' },
  CONFIRMATION: { label: 'Confirmation needed', className: 'bg-amber-50 text-amber-700' },
  COMPLETED: { label: 'Saved', className: 'bg-emerald-50 text-emerald-700' },
  CANCELLED: { label: 'Cancelled', className: 'bg-slate-100 text-slate-600' },
  FAILED: { label: 'Not completed', className: 'bg-rose-50 text-rose-700' },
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

const STUDENT_CARDS = {
  ADD_STUDENT: {
    label: 'Student created & enrolled',
    badge: 'Verified',
    badgeTone: 'emerald',
    icon: CheckCircle2,
    tone: 'border-emerald-200 bg-emerald-50/40 text-emerald-700',
    footer: 'Database synced',
    link: '/students',
    linkLabel: 'View in Students',
  },
  WITHDRAW_STUDENT: {
    label: 'Student withdrawn',
    badge: 'Record kept',
    badgeTone: 'amber',
    icon: UserMinus,
    tone: 'border-amber-200 bg-amber-50/50 text-amber-700',
    footer: 'Available in withdrawn students',
    link: '/students?status=withdrawn',
    linkLabel: 'View withdrawn',
  },
  RESTORE_STUDENT: {
    label: 'Student restored',
    badge: 'Active again',
    badgeTone: 'emerald',
    icon: RotateCcw,
    tone: 'border-emerald-200 bg-emerald-50/40 text-emerald-700',
    footer: 'Active operations synced',
    link: '/students',
    linkLabel: 'View in Students',
  },
  TRANSFER_STUDENT: {
    label: 'Student transferred',
    badge: 'History recorded',
    badgeTone: 'indigo',
    icon: ArrowRightLeft,
    tone: 'border-indigo-200 bg-indigo-50/50 text-indigo-700',
    footer: 'Transfer history updated',
    link: '/students',
    linkLabel: 'View in Students',
  },
  UPDATE_STUDENT: {
    label: 'Student updated',
    badge: 'Saved',
    badgeTone: 'indigo',
    icon: Pencil,
    tone: 'border-indigo-200 bg-indigo-50/50 text-indigo-700',
    footer: 'Profile synced',
    link: '/students',
    linkLabel: 'View in Students',
  },
};

const BRANCH_CARDS = {
  CREATE_BRANCH: {
    label: 'Branch created',
    badge: 'Code assigned',
    badgeTone: 'emerald',
    icon: CheckCircle2,
    tone: 'border-emerald-200 bg-emerald-50/40 text-emerald-700',
  },
  UPDATE_BRANCH_ADDRESS: {
    label: 'Branch updated',
    badge: 'Saved',
    badgeTone: 'indigo',
    icon: Pencil,
    tone: 'border-indigo-200 bg-indigo-50/50 text-indigo-700',
  },
  ARCHIVE_BRANCH: {
    label: 'Branch archived',
    badge: 'History preserved',
    badgeTone: 'amber',
    icon: Building2,
    tone: 'border-amber-200 bg-amber-50/50 text-amber-700',
  },
  RESTORE_BRANCH: {
    label: 'Branch restored',
    badge: 'Active again',
    badgeTone: 'emerald',
    icon: RotateCcw,
    tone: 'border-emerald-200 bg-emerald-50/40 text-emerald-700',
  },
};

function StudentCard({ data, action }) {
  const config = STUDENT_CARDS[action] || STUDENT_CARDS.ADD_STUDENT;
  const Icon = config.icon;
  const withdrawn = data.status === 'WITHDRAWN' || data.active === false;

  return (
    <div className={cn('mt-2.5 rounded-xl border p-3', config.tone)}>
      <div className="flex items-center justify-between gap-2">
        <span className="flex items-center gap-1.5 text-[11px] font-bold">
          <Icon className="h-3.5 w-3.5" />
          {config.label}
        </span>
        <Badge tone={config.badgeTone}>{config.badge}</Badge>
      </div>
      <div className="mt-2.5 flex items-center gap-3">
        <Avatar name={data.fullName} className="h-10 w-10 text-xs" />
        <div className="min-w-0 flex-1">
          <p className="truncate text-sm font-bold text-slate-900">{data.fullName}</p>
          <p className="text-[11px] text-slate-500">{data.contactNumber}</p>
        </div>
        <Badge tone={withdrawn ? 'rose' : 'emerald'}>{withdrawn ? 'Withdrawn' : 'Active'}</Badge>
      </div>
      <div className="mt-2.5 grid grid-cols-2 gap-2 border-t border-slate-200/60 pt-2 text-[10px]">
        <div>
          <span className="block font-bold uppercase tracking-wider text-slate-400">Branch</span>
          <span className="font-semibold text-slate-700">{data.branchName || '—'}</span>
        </div>
        <div>
          <span className="block font-bold uppercase tracking-wider text-slate-400">Batch</span>
          <span className="font-semibold text-slate-700">{data.batchName || 'Not assigned'}</span>
        </div>
      </div>
      {withdrawn && (data.withdrawnAt || data.withdrawalReason) && (
        <div className="mt-2 rounded-lg bg-white/70 px-2 py-1.5 text-[10px] font-medium text-slate-600">
          {data.withdrawnAt ? `Withdrawn ${formatDateTime(data.withdrawnAt)}` : 'Withdrawn'}
          {data.withdrawalReason ? ` · ${data.withdrawalReason}` : ''}
        </div>
      )}
      <div className="mt-2.5 flex items-center justify-between border-t border-slate-200/60 pt-2">
        <span className="text-[10px] font-semibold">{config.footer}</span>
        <Link to={config.link} className="flex items-center gap-1 text-[10px] font-bold text-indigo-600 hover:underline">
          {config.linkLabel} <ArrowRight className="h-3 w-3" />
        </Link>
      </div>
    </div>
  );
}

function BranchCard({ data, action }) {
  const config = BRANCH_CARDS[action] || BRANCH_CARDS.CREATE_BRANCH;
  const Icon = config.icon;
  const archived = data.status === 'ARCHIVED';

  return (
    <div className={cn('mt-2.5 rounded-xl border p-3', config.tone)}>
      <div className="flex items-center justify-between gap-2">
        <span className="flex items-center gap-1.5 text-[11px] font-bold">
          <Icon className="h-3.5 w-3.5" />
          {config.label}
        </span>
        <Badge tone={config.badgeTone}>{config.badge}</Badge>
      </div>
      <div className="mt-2.5 flex items-start justify-between gap-2">
        <div className="min-w-0">
          <p className="truncate text-sm font-bold text-slate-900">{data.name}</p>
          <p className="mt-0.5 flex items-center gap-1 text-[10px] font-semibold text-slate-500">
            <Hash className="h-2.5 w-2.5" />
            {data.branchCode || 'No code'}
            {data.city ? ` · ${data.city}` : ''}
            {data.state ? `, ${data.state}` : ''}
          </p>
        </div>
        <Badge tone={archived ? 'slate' : 'emerald'}>{archived ? 'Archived' : 'Active'}</Badge>
      </div>
      <div className="mt-2.5 space-y-1 border-t border-slate-200/60 pt-2 text-[10px]">
        <p className="flex items-start gap-1.5 font-medium text-slate-600">
          <MapPin className="mt-0.5 h-3 w-3 shrink-0 text-slate-400" />
          {data.address || 'Address not set'}
          {data.postalCode ? ` · ${data.postalCode}` : ''}
        </p>
        <div className="flex items-center justify-between">
          <span className="flex items-center gap-1 font-semibold text-slate-600">
            <Users className="h-3 w-3 text-slate-400" />
            {data.activeStudentCount ?? 0} active {Number(data.activeStudentCount) === 1 ? 'student' : 'students'}
          </span>
          <Link to="/branches" className="flex items-center gap-1 font-bold text-indigo-600 hover:underline">
            Open branches <ArrowRight className="h-3 w-3" />
          </Link>
        </div>
      </div>
    </div>
  );
}

function BranchList({ data }) {
  return (
    <div className="mt-2.5 divide-y divide-slate-100 overflow-hidden rounded-xl border border-slate-200 bg-white">
      {data.map((branch) => {
        const archived = branch.status === 'ARCHIVED';
        return (
          <div key={branch.id} className="flex items-center justify-between gap-2 px-3 py-2">
            <div className="flex min-w-0 items-center gap-2">
              <span className="rounded-md bg-indigo-50 p-1 text-indigo-600">
                <Building2 className="h-3 w-3" />
              </span>
              <div className="min-w-0">
                <p className="truncate text-[11px] font-bold text-slate-800">{branch.name}</p>
                <p className="truncate text-[10px] text-slate-400">
                  {branch.branchCode || 'No code'}
                  {branch.city ? ` · ${branch.city}` : ''}
                  {` · ${branch.activeStudentCount ?? 0} active`}
                </p>
              </div>
            </div>
            <Badge tone={archived ? 'slate' : 'emerald'}>{archived ? 'Archived' : 'Active'}</Badge>
          </div>
        );
      })}
    </div>
  );
}

function BulkTransferCard({ data }) {
  return (
    <div className="mt-2.5 rounded-xl border border-indigo-200 bg-indigo-50/50 p-3 text-indigo-700">
      <div className="flex items-center justify-between">
        <span className="flex items-center gap-1.5 text-[11px] font-bold">
          <ArrowRightLeft className="h-3.5 w-3.5" />
          Bulk transfer completed
        </span>
        <Badge tone="indigo">Confirmed</Badge>
      </div>
      <div className="mt-2 flex items-center justify-between gap-2 rounded-lg bg-white/70 px-2.5 py-2">
        <div className="min-w-0">
          <p className="truncate text-[11px] font-bold text-slate-800">{data.fromBranch || 'Source branch'}</p>
          <p className="text-[9px] font-semibold uppercase tracking-wider text-slate-400">From</p>
        </div>
        <ArrowRightLeft className="h-4 w-4 shrink-0 text-indigo-500" />
        <div className="min-w-0 text-right">
          <p className="truncate text-[11px] font-bold text-slate-800">{data.toBranch || 'Destination branch'}</p>
          <p className="text-[9px] font-semibold uppercase tracking-wider text-slate-400">To</p>
        </div>
      </div>
      <p className="mt-2 text-[10px] font-semibold">
        {data.transferredCount} {Number(data.transferredCount) === 1 ? 'student' : 'students'} moved · each
        transfer is recorded in the student&apos;s history.
      </p>
      <Link to="/students" className="mt-2 flex items-center gap-1 text-[10px] font-bold text-indigo-600 hover:underline">
        Open student registry <ArrowRight className="h-3 w-3" />
      </Link>
    </div>
  );
}

function OverviewCard({ data }) {
  const items = [
    { label: 'Students', value: data.totalStudents, icon: Users, tone: 'text-indigo-600 bg-indigo-50' },
    { label: 'Batches', value: data.activeBatches, icon: CalendarDays, tone: 'text-purple-600 bg-purple-50' },
    { label: 'Today’s classes', value: data.todayClasses, icon: Clock, tone: 'text-emerald-600 bg-emerald-50' },
    {
      label: 'Pending fees',
      value: formatCurrency(data.pendingFees),
      icon: Wallet,
      tone: 'text-rose-600 bg-rose-50',
    },
  ];
  return (
    <div className="mt-2.5 rounded-xl border border-slate-200 bg-slate-50/60 p-3">
      <p className="text-[10px] font-bold uppercase tracking-wider text-slate-400">
        {data.branchName} · branch snapshot
      </p>
      <div className="mt-2 grid grid-cols-2 gap-2">
        {items.map(({ label, value, icon: Icon, tone }) => (
          <div key={label} className="rounded-lg border border-slate-200/70 bg-white p-2">
            <div className="flex items-center gap-1.5">
              <span className={cn('rounded-md p-1', tone)}>
                <Icon className="h-3 w-3" />
              </span>
              <span className="text-[9px] font-bold uppercase tracking-wider text-slate-400">{label}</span>
            </div>
            <p className="mt-1 text-sm font-black text-slate-900">{value}</p>
          </div>
        ))}
      </div>
      <div className="mt-2 flex items-center justify-between">
        <span className="text-[10px] text-slate-400">
          Attendance today: {data.todayPresentAttendance}/{data.todayTotalAttendanceRecorded} present
        </span>
        <Link to="/overview" className="flex items-center gap-1 text-[10px] font-bold text-indigo-600 hover:underline">
          Open dashboard <ArrowRight className="h-3 w-3" />
        </Link>
      </div>
    </div>
  );
}

function FeesCard({ data }) {
  return (
    <div className="mt-2.5 overflow-hidden rounded-xl border border-rose-200">
      <div className="flex items-center justify-between bg-rose-50 px-3 py-2">
        <div>
          <p className="text-[10px] font-bold uppercase tracking-wider text-rose-500">Outstanding tuition</p>
          <p className="text-sm font-black text-rose-700">
            {formatCurrency(data.total)} pending
            <span className="ml-1 text-[11px] font-semibold text-rose-500">
              across {data.count} {data.count === 1 ? 'record' : 'records'}
            </span>
          </p>
        </div>
        <Badge tone="rose">Action</Badge>
      </div>
      {data.records?.length > 0 && (
        <div className="divide-y divide-slate-100 bg-white">
          {data.records.map((record) => (
            <div key={record.id} className="flex items-center justify-between gap-2 px-3 py-2">
              <div className="min-w-0">
                <p className="truncate text-[11px] font-bold text-slate-800">{record.studentName}</p>
                <p className="truncate text-[10px] text-slate-400">
                  {record.title} · due {formatDate(record.dueDate)}
                </p>
              </div>
              <span className="shrink-0 text-[11px] font-black text-rose-600">
                {formatCurrency(record.pendingAmount)}
              </span>
            </div>
          ))}
        </div>
      )}
      <Link
        to="/fees"
        className="flex items-center justify-center gap-1 border-t border-slate-100 bg-slate-50 px-3 py-2 text-[10px] font-bold text-indigo-600 hover:bg-slate-100"
      >
        Open full fee ledger <ArrowRight className="h-3 w-3" />
      </Link>
    </div>
  );
}

function ScheduleCard({ data }) {
  return (
    <div className="mt-2.5 overflow-hidden rounded-xl border border-slate-200">
      <div className="flex items-center justify-between bg-slate-50 px-3 py-2">
        <p className="text-[10px] font-bold uppercase tracking-wider text-slate-500">Today's classes</p>
        <Badge tone="indigo">{data.length} sessions</Badge>
      </div>
      <div className="divide-y divide-slate-100 bg-white">
        {data.map((session) => (
          <div key={session.id} className="flex items-center justify-between gap-2 px-3 py-2">
            <div className="min-w-0">
              <p className="truncate text-[11px] font-bold text-slate-800">{session.batchName}</p>
              <p className="flex items-center gap-1 text-[10px] text-slate-400">
                <MapPin className="h-2.5 w-2.5" />
                {session.roomOrLocation || 'Room not set'}
              </p>
            </div>
            <span className="shrink-0 rounded-md bg-indigo-50 px-1.5 py-0.5 text-[10px] font-bold text-indigo-600">
              {formatTimeRange(session.startTime, session.endTime)}
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}

function StudentList({ data }) {
  return (
    <div className="mt-2.5 divide-y divide-slate-100 overflow-hidden rounded-xl border border-slate-200 bg-white">
      {data.map((student) => {
        const withdrawn = student.status === 'WITHDRAWN' || student.active === false;
        return (
          <div key={student.id} className="flex items-center justify-between gap-2 px-3 py-2">
            <div className="flex min-w-0 items-center gap-2">
              <Avatar name={student.fullName} className="h-7 w-7 text-[9px]" />
              <div className="min-w-0">
                <p className="truncate text-[11px] font-bold text-slate-800">{student.fullName}</p>
                <p className="truncate text-[10px] text-slate-400">
                  {student.contactNumber} · {student.branchName || 'No branch'}
                  {student.batchName ? ` · ${student.batchName}` : ''}
                </p>
              </div>
            </div>
            <Badge tone={withdrawn ? 'rose' : 'emerald'}>{withdrawn ? 'Withdrawn' : 'Active'}</Badge>
          </div>
        );
      })}
    </div>
  );
}

function BatchList({ data }) {
  return (
    <div className="mt-2.5 divide-y divide-slate-100 overflow-hidden rounded-xl border border-slate-200 bg-white">
      {data.map((batch) => (
        <div key={batch.id} className="flex items-center justify-between gap-2 px-3 py-2">
          <div className="min-w-0">
            <p className="truncate text-[11px] font-bold text-slate-800">{batch.name}</p>
            <p className="truncate text-[10px] text-slate-400">
              {batch.scheduleDays || 'Days not set'} · {batch.timings || 'Timing not set'}
            </p>
          </div>
          <span className="shrink-0 rounded-md bg-slate-100 px-1.5 py-0.5 text-[10px] font-bold text-slate-600">
            {batch.studentCount}
            {batch.maxCapacity ? `/${batch.maxCapacity}` : ''} students
          </span>
        </div>
      ))}
    </div>
  );
}

function AttendanceCard({ data }) {
  return (
    <div className="mt-2.5 rounded-xl border border-emerald-200 bg-emerald-50/40 p-3">
      <div className="flex items-center justify-between">
        <span className="flex items-center gap-1.5 text-[11px] font-bold text-emerald-700">
          <CheckCircle2 className="h-3.5 w-3.5" />
          Attendance saved
        </span>
        <Badge tone="emerald">Verified</Badge>
      </div>
      <p className="mt-1.5 text-[11px] text-slate-600">
        {data.count} {data.count === 1 ? 'student' : 'students'} marked{' '}
        <span className="font-bold text-slate-800">{data.status.toLowerCase()}</span>
        {data.batchName ? ` in ${data.batchName}` : ''}.
      </p>
      <Link to="/attendance" className="mt-2 flex items-center gap-1 text-[10px] font-bold text-indigo-600 hover:underline">
        Open attendance register <ArrowRight className="h-3 w-3" />
      </Link>
    </div>
  );
}

function PaymentCard({ data }) {
  return (
    <div className="mt-2.5 rounded-xl border border-emerald-200 bg-emerald-50/40 p-3">
      <div className="flex items-center justify-between">
        <span className="flex items-center gap-1.5 text-[11px] font-bold text-emerald-700">
          <CreditCard className="h-3.5 w-3.5" />
          Payment recorded
        </span>
        <Badge tone="emerald">Ledger updated</Badge>
      </div>
      <div className="mt-2 flex items-end justify-between">
        <div>
          <p className="text-lg font-black text-slate-900">{formatCurrency(data.amount)}</p>
          <p className="text-[10px] text-slate-500">
            {data.studentName} · {formatDate(data.paymentDate)} ·{' '}
            {(data.paymentMethod || 'CASH').toLowerCase().replace('_', ' ')}
          </p>
        </div>
        <Link to="/fees" className="flex items-center gap-1 text-[10px] font-bold text-indigo-600 hover:underline">
          Fee ledger <ArrowRight className="h-3 w-3" />
        </Link>
      </div>
    </div>
  );
}

function Body({ message }) {
  const { kind, data, text, action } = message;

  if (kind === 'error') {
    return (
      <div className="flex items-start gap-2 rounded-xl border border-rose-200 bg-rose-50 px-3 py-2.5 text-[11px] font-medium text-rose-700">
        <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
        <span>{text}</span>
      </div>
    );
  }

  return (
    <>
      {text && <p className="text-[11.5px] leading-relaxed text-slate-700">{text}</p>}
      {kind === 'student' && data && <StudentCard data={data} action={action} />}
      {kind === 'branch' && data && <BranchCard data={data} action={action} />}
      {kind === 'branches' && data && <BranchList data={data} />}
      {kind === 'transferBulk' && data && <BulkTransferCard data={data} />}
      {kind === 'overview' && data && <OverviewCard data={data} />}
      {kind === 'fees' && data && <FeesCard data={data} />}
      {kind === 'schedule' && data && <ScheduleCard data={data} />}
      {kind === 'students' && data && <StudentList data={data} />}
      {kind === 'batches' && data && <BatchList data={data} />}
      {kind === 'attendance' && data && <AttendanceCard data={data} />}
      {kind === 'payment' && data && <PaymentCard data={data} />}
    </>
  );
}

export default function AiMessage({ message, userName }) {
  if (message.role === 'user') {
    return (
      <div className="flex animate-fade-in justify-end gap-2.5">
        <div className="max-w-[82%]">
          <div className="mb-1 flex items-center justify-end gap-1.5 text-[10px] font-medium text-slate-400">
            {message.source === 'voice' && (
              <span className="flex items-center gap-0.5 rounded bg-indigo-50 px-1 py-0.5 font-bold text-indigo-500">
                <Mic className="h-2.5 w-2.5" /> Voice
              </span>
            )}
            <span>{message.time}</span>
          </div>
          <div className="rounded-2xl rounded-tr-sm bg-indigo-600 px-4 py-2.5 text-xs font-medium leading-relaxed text-white shadow-sm shadow-indigo-200">
            {message.text}
          </div>
        </div>
        <div className="mt-4 flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-gradient-to-tr from-indigo-500 to-purple-600 text-[9px] font-bold text-white">
          {initialsOf(userName)}
        </div>
      </div>
    );
  }

  return (
    <div className="flex animate-fade-in gap-2.5">
      <div className="mt-4 flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-indigo-600 text-white shadow-sm shadow-indigo-200">
        <Sparkles className="h-3.5 w-3.5" />
      </div>
      <div className="min-w-0 flex-1">
        <div className="mb-1 flex flex-wrap items-center gap-1.5 text-[10px] text-slate-400">
          <span className="font-bold text-slate-700">TutorFlow Assistant</span>
          {KIND_LABELS[message.kind] && (
            <span className="rounded bg-slate-100 px-1.5 py-0.5 font-semibold text-slate-500">
              {KIND_LABELS[message.kind]}
            </span>
          )}
          {message.outcome && OUTCOME_LABELS[message.outcome] && (
            <span
              className={cn(
                'rounded px-1.5 py-0.5 font-bold',
                OUTCOME_LABELS[message.outcome].className
              )}
            >
              {OUTCOME_LABELS[message.outcome].label}
            </span>
          )}
          <span>{message.time}</span>
        </div>
        <div className="rounded-2xl rounded-tl-sm border border-slate-200 bg-white px-4 py-3 shadow-2xs">
          <Body message={message} />
          {message.meta && (
            <div className="mt-2 flex items-center gap-1.5 border-t border-slate-100 pt-2 text-[9px] font-semibold text-slate-400">
              <Wrench className="h-2.5 w-2.5" />
              {message.meta}
              <CheckCircle2 className="h-2.5 w-2.5 text-emerald-500" />
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

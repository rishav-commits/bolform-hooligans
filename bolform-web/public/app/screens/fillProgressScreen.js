import { safeTextContent } from '../security/sanitizer.js';
import { JOB_STATUS } from '../queue/models.js';

function statusBadgeClass(status) {
  switch (status) {
    case JOB_STATUS.SAVED:
      return 'bg-green-100 text-green-800';
    case JOB_STATUS.FILLING:
    case JOB_STATUS.VERIFYING:
      return 'bg-blue-100 text-blue-800';
    case JOB_STATUS.NEEDS_ATTENTION:
    case JOB_STATUS.UNKNOWN:
      return 'bg-red-100 text-red-800';
    default:
      return 'bg-gray-100 text-gray-800';
  }
}

export function renderFillProgressScreen(container, state, callbacks) {
  container.innerHTML = '';

  const wrapper = document.createElement('div');
  wrapper.className = 'max-w-5xl mx-auto w-full p-4 sm:p-6 space-y-4';

  // Header
  const header = document.createElement('div');
  header.className = 'gov-card p-4 flex flex-wrap items-center justify-between gap-2';
  const h1 = document.createElement('h1');
  h1.className = 'text-lg sm:text-xl font-bold text-blue-900';
  h1.textContent = 'Simulated Portal Auto-Fill & Verification (Mock Forms) / प्रपत्र स्वतः भरण';

  const modePill = document.createElement('span');
  modePill.className = 'mock-pill';
  modePill.textContent = 'Local Mock Sandbox';

  header.append(h1, modePill);
  wrapper.appendChild(header);

  // Section 1: Portal Fill Status
  const statusSection = document.createElement('div');
  statusSection.className = 'bg-white border border-gray-300 rounded overflow-hidden shadow-sm';

  const statusSecHeader = document.createElement('div');
  statusSecHeader.className = 'bg-gray-100 border-b border-gray-300 px-4 py-2 text-xs font-bold uppercase tracking-wide text-blue-900';
  statusSecHeader.textContent = '1. Portal Fill Status / प्रपत्र स्थिति';
  statusSection.appendChild(statusSecHeader);

  const jobsList = document.createElement('div');
  jobsList.className = 'grid grid-cols-1 md:grid-cols-3 gap-3 p-4';

  for (const job of state.fillJobs) {
    const profile = state.profiles.find((p) => p.profileId === job.profileId);
    const progress = state.jobProgress?.[job.profileId] || { filled: 0, verifiedPages: 0 };

    const card = document.createElement('div');
    card.id = `job-card-${job.profileId}`;
    card.className = 'bg-gray-50 rounded p-3 space-y-2 border border-gray-300';

    const topRow = document.createElement('div');
    topRow.className = 'flex items-start justify-between gap-2';

    const title = document.createElement('div');
    title.className = 'font-bold text-sm text-gray-900';
    safeTextContent(title, profile ? profile.formTitle : job.profileId);

    const badge = document.createElement('span');
    badge.id = `job-badge-${job.profileId}`;
    badge.className = `px-2 py-0.5 rounded text-xs font-bold shrink-0 ${statusBadgeClass(job.status)}`;
    safeTextContent(badge, job.status);

    topRow.append(title, badge);
    card.appendChild(topRow);

    const info = document.createElement('div');
    info.id = `job-info-${job.profileId}`;
    info.className = 'text-xs text-gray-600';
    safeTextContent(
      info,
      `Fields filled: ${progress.filled} • Pages verified: ${progress.verifiedPages}${
        job.fillMs ? ` • ${job.fillMs} ms` : ''
      }`
    );
    card.appendChild(info);

    const actionRow = document.createElement('div');
    actionRow.className = 'flex items-center justify-between pt-1';

    const viewBtn = document.createElement('button');
    viewBtn.type = 'button';
    viewBtn.className = 'px-2.5 py-1 rounded bg-white hover:bg-blue-50 text-xs font-semibold text-blue-900 border border-gray-300';
    viewBtn.textContent = 'View Form Below';
    viewBtn.addEventListener('click', () => callbacks.onViewTab(job.profileId));
    actionRow.appendChild(viewBtn);

    const errSlot = document.createElement('div');
    errSlot.id = `job-extra-${job.profileId}`;
    actionRow.appendChild(errSlot);

    card.appendChild(actionRow);
    jobsList.appendChild(card);
  }
  statusSection.appendChild(jobsList);
  wrapper.appendChild(statusSection);

  // Section 2: Embedded Multi-Portal Viewport (Tabbed Iframes)
  const viewerCard = document.createElement('div');
  viewerCard.className = 'bg-white border border-gray-300 rounded overflow-hidden shadow-sm';

  const viewerSecHeader = document.createElement('div');
  viewerSecHeader.className = 'bg-gray-100 border-b border-gray-300 px-4 py-2 text-xs font-bold uppercase tracking-wide text-blue-900';
  viewerSecHeader.textContent = '2. Simulated Portal Preview / प्रपत्र पूर्वावलोकन';
  viewerCard.appendChild(viewerSecHeader);

  const tabBar = document.createElement('div');
  tabBar.className = 'flex flex-wrap items-center gap-1.5 px-4 py-2 bg-gray-50 border-b border-gray-300';

  const frameHost = document.createElement('div');
  frameHost.className = 'relative w-full bg-white';
  frameHost.style.height = '680px';

  const initialActiveId = state.activePortalTab || state.fillJobs[0]?.profileId || null;

  const switchActivePortalTab = (targetProfileId) => {
    state.activePortalTab = targetProfileId;
    for (const job of state.fillJobs) {
      const isActive = job.profileId === targetProfileId;
      const tabBtn = document.getElementById(`portal-tab-${job.profileId}`);
      const frameEl = document.getElementById(`portal-frame-${job.profileId}`);
      if (tabBtn) {
        tabBtn.className = isActive
          ? 'px-3 py-1.5 rounded text-xs font-bold bg-blue-900 text-white'
          : 'px-3 py-1.5 rounded text-xs font-semibold bg-white text-gray-800 hover:bg-gray-200 border border-gray-300';
      }
      if (frameEl) {
        if (isActive) {
          frameEl.style.visibility = 'visible';
          frameEl.style.pointerEvents = 'auto';
          frameEl.style.zIndex = '10';
        } else {
          frameEl.style.visibility = 'hidden';
          frameEl.style.pointerEvents = 'none';
          frameEl.style.zIndex = '0';
        }
      }
    }
  };

  for (const job of state.fillJobs) {
    const profile = state.profiles.find((p) => p.profileId === job.profileId);
    const isInitial = job.profileId === initialActiveId;

    const tabBtn = document.createElement('button');
    tabBtn.type = 'button';
    tabBtn.id = `portal-tab-${job.profileId}`;
    tabBtn.className = isInitial
      ? 'px-3 py-1.5 rounded text-xs font-bold bg-blue-900 text-white'
      : 'px-3 py-1.5 rounded text-xs font-semibold bg-white text-gray-800 hover:bg-gray-200 border border-gray-300';
    safeTextContent(tabBtn, profile ? profile.formTitle : job.profileId);
    tabBtn.addEventListener('click', () => switchActivePortalTab(job.profileId));
    tabBar.appendChild(tabBtn);

    const iframe = document.createElement('iframe');
    iframe.id = `portal-frame-${job.profileId}`;
    iframe.title = profile ? profile.formTitle : job.profileId;
    iframe.className = 'absolute inset-0 w-full h-full border-0 bg-white';
    iframe.style.visibility = isInitial ? 'visible' : 'hidden';
    iframe.style.pointerEvents = isInitial ? 'auto' : 'none';
    iframe.style.zIndex = isInitial ? '10' : '0';
    frameHost.appendChild(iframe);

    // Register mounted iframe with UINavigator
    callbacks.onRegisterFrame?.(job.profileId, iframe);
  }

  // Allow UINavigator.focusTab() to switch tabs automatically
  callbacks.onBindFocusHandler?.(switchActivePortalTab);

  viewerCard.append(tabBar, frameHost);
  wrapper.appendChild(viewerCard);

  // Footer
  const footer = document.createElement('div');
  footer.className = 'flex justify-end pt-2';
  const reportBtn = document.createElement('button');
  reportBtn.type = 'button';
  reportBtn.id = 'view-final-report-btn';
  reportBtn.className = 'px-6 py-2.5 rounded-md gov-btn-primary font-semibold disabled:opacity-50';
  reportBtn.textContent = 'View Final Report →';

  const allDone = state.fillJobs.length > 0 && state.fillJobs.every(
    (j) => j.status === JOB_STATUS.SAVED || j.status === JOB_STATUS.NEEDS_ATTENTION || j.status === JOB_STATUS.UNKNOWN
  );
  reportBtn.disabled = !allDone;
  reportBtn.addEventListener('click', () => callbacks.onViewReport());
  footer.appendChild(reportBtn);
  wrapper.appendChild(footer);

  container.appendChild(wrapper);
  updateFillProgressDOM(state, callbacks);
}

// Updates badges, counters, and error retry buttons in-place WITHOUT destroying mounted iframes
export function updateFillProgressDOM(state, callbacks) {
  for (const job of state.fillJobs) {
    const progress = state.jobProgress?.[job.profileId] || { filled: 0, verifiedPages: 0 };

    const badge = document.getElementById(`job-badge-${job.profileId}`);
    if (badge) {
      badge.className = `px-2 py-0.5 rounded-full text-xs font-bold shrink-0 ${statusBadgeClass(job.status)}`;
      safeTextContent(badge, job.status);
    }

    const info = document.getElementById(`job-info-${job.profileId}`);
    if (info) {
      safeTextContent(
        info,
        `Fields filled: ${progress.filled} • Pages verified: ${progress.verifiedPages}${
          job.fillMs ? ` • ${job.fillMs} ms` : ''
        }`
      );
    }

    const extra = document.getElementById(`job-extra-${job.profileId}`);
    if (extra) {
      extra.innerHTML = '';
      if (job.status === JOB_STATUS.SAVED) {
        const ok = document.createElement('span');
        ok.className = 'text-xs text-green-700 font-semibold';
        ok.textContent = 'Ready to Submit';
        extra.appendChild(ok);
      } else if (job.status === JOB_STATUS.NEEDS_ATTENTION || job.status === JOB_STATUS.UNKNOWN) {
        const retryBtn = document.createElement('button');
        retryBtn.type = 'button';
        retryBtn.className = 'px-2.5 py-1 rounded bg-red-600 text-white text-xs font-semibold hover:bg-red-700';
        retryBtn.textContent = `Retry (${job.failedStep || 'Error'})`;
        retryBtn.addEventListener('click', () => callbacks.onRetryJob(job.jobId));
        extra.appendChild(retryBtn);
      }
    }
  }

  const reportBtn = document.getElementById('view-final-report-btn');
  if (reportBtn) {
    const allDone = state.fillJobs.length > 0 && state.fillJobs.every(
      (j) => j.status === JOB_STATUS.SAVED || j.status === JOB_STATUS.NEEDS_ATTENTION || j.status === JOB_STATUS.UNKNOWN
    );
    reportBtn.disabled = !allDone;
  }
}

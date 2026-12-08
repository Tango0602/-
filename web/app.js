const state = {
  tasks: [],
  stats: { total: 0, incomplete: 0, completed: 0, overdue: 0, dueSoon: 0, today: '' },
  filter: 'all',
  search: '',
  collapsedIds: new Set(),
  inlineSubtaskParentId: null,
  editingTaskId: null,
  confirmDeleteId: null
};

const els = {
  statIncomplete: document.getElementById('stat-incomplete'),
  statCompleted: document.getElementById('stat-completed'),
  statDueSoon: document.getElementById('stat-due-soon'),
  statOverdue: document.getElementById('stat-overdue'),
  progressFill: document.getElementById('progress-fill'),
  syncLabel: document.getElementById('sync-label'),
  createForm: document.getElementById('create-form'),
  taskTitle: document.getElementById('task-title'),
  taskParent: document.getElementById('task-parent'),
  taskDue: document.getElementById('task-due'),
  formError: document.getElementById('form-error'),
  searchInput: document.getElementById('search-input'),
  filterButtons: Array.from(document.querySelectorAll('.filter-pill')),
  expandAllBtn: document.getElementById('expand-all-btn'),
  collapseAllBtn: document.getElementById('collapse-all-btn'),
  reloadBtn: document.getElementById('reload-btn'),
  saveBtn: document.getElementById('save-btn'),
  taskTree: document.getElementById('task-tree'),
  emptyState: document.getElementById('empty-state'),
  emptyTitle: document.getElementById('empty-title'),
  emptySubtitle: document.getElementById('empty-subtitle'),
  toast: document.getElementById('toast')
};

let toastTimer = null;

function showToast(message, isError = false) {
  els.toast.textContent = message;
  els.toast.classList.toggle('is-error', isError);
  els.toast.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    els.toast.hidden = true;
  }, isError ? 4000 : 2600);
}

function setFormError(message) {
  if (!message) {
    els.formError.hidden = true;
    els.formError.textContent = '';
    return;
  }
  els.formError.textContent = message;
  els.formError.hidden = false;
}

async function apiRequest(url, options = {}) {
  const response = await fetch(url, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(payload.error || `Request failed (${response.status})`);
    error.status = response.status;
    throw error;
  }
  return payload;
}

async function handleActionError(err) {
  showToast(err.message, true);
  if (err.status === 404) {
    try {
      const fresh = await apiRequest('/api/tasks');
      applyServerState(fresh);
    } catch (_) {
      // Keep error toast visible if follow-up refresh also fails.
    }
  }
}

function applyServerState(payload) {
  state.tasks = payload.tasks || [];
  state.stats = payload.stats || state.stats;
  renderAll();
}

function getDueCategory(task) {
  if (!task.dueDate || task.completed) return null;
  const today = state.stats.today || new Date().toISOString().slice(0, 10);
  if (task.dueDate < today) return 'overdue';
  const todayDate = new Date(`${today}T00:00:00`);
  const dueDate = new Date(`${task.dueDate}T00:00:00`);
  const diffDays = Math.round((dueDate - todayDate) / 86400000);
  if (diffDays <= 3) return 'due-soon';
  return 'scheduled';
}

function taskMatchesSelf(task) {
  const query = state.search.trim().toLowerCase();
  if (query) {
    const idTag = `#${task.id}`;
    const matchesText = task.title.toLowerCase().includes(query)
      || String(task.id) === query
      || idTag === query;
    if (!matchesText) return false;
  }

  switch (state.filter) {
    case 'incomplete':
      return !task.completed;
    case 'completed':
      return task.completed;
    case 'due-soon':
      return getDueCategory(task) === 'due-soon';
    case 'overdue':
      return getDueCategory(task) === 'overdue';
    default:
      return true;
  }
}

function filterTree(nodes) {
  const result = [];
  for (const node of nodes) {
    const filteredChildren = filterTree(node.subtasks || []);
    if (taskMatchesSelf(node) || filteredChildren.length > 0) {
      result.push({ ...node, subtasks: filteredChildren });
    }
  }
  return result;
}

function collectParentOptions(nodes, depth = 0, list = []) {
  for (const node of nodes) {
    list.push({ id: node.id, title: node.title, depth });
    collectParentOptions(node.subtasks || [], depth + 1, list);
  }
  return list;
}

function collectCollapsibleIds(nodes, ids = []) {
  for (const node of nodes) {
    if (node.subtasks && node.subtasks.length > 0) {
      ids.push(node.id);
      collectCollapsibleIds(node.subtasks, ids);
    }
  }
  return ids;
}

function renderStats() {
  const { total = 0, incomplete = 0, completed = 0, overdue = 0, dueSoon = 0, dataFile } = state.stats;
  els.statIncomplete.textContent = String(incomplete);
  els.statCompleted.textContent = `${completed} / ${total}`;
  els.statDueSoon.textContent = String(dueSoon);
  els.statOverdue.textContent = String(overdue);
  const pct = total === 0 ? 0 : Math.round((completed / total) * 100);
  els.progressFill.style.width = `${pct}%`;
  if (dataFile) {
    els.syncLabel.textContent = `Synced with ${dataFile}`;
  }
}

function renderParentSelect() {
  const current = els.taskParent.value;
  const options = collectParentOptions(state.tasks);
  els.taskParent.innerHTML = '';

  const rootOption = document.createElement('option');
  rootOption.value = '';
  rootOption.textContent = 'Top-level task';
  els.taskParent.appendChild(rootOption);

  for (const opt of options) {
    const el = document.createElement('option');
    el.value = String(opt.id);
    const prefix = opt.depth > 0 ? `${'\u00A0\u00A0'.repeat(opt.depth)}\u21B3 ` : '';
    el.textContent = `${prefix}#${opt.id} \u2014 ${opt.title}`;
    els.taskParent.appendChild(el);
  }

  if (current && options.some((opt) => String(opt.id) === current)) {
    els.taskParent.value = current;
  }
}

function formatDueText(dueDate, category) {
  if (!dueDate) return '';
  if (category === 'overdue') return `Overdue (${dueDate})`;
  const today = state.stats.today || new Date().toISOString().slice(0, 10);
  if (dueDate === today) return `Due today (${dueDate})`;
  return `Due ${dueDate}`;
}

function createCheckIcon() {
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  svg.setAttribute('viewBox', '0 0 16 16');
  svg.setAttribute('width', '12');
  svg.setAttribute('height', '12');
  svg.setAttribute('fill', 'none');
  svg.setAttribute('stroke', 'currentColor');
  svg.setAttribute('stroke-width', '2.4');
  svg.setAttribute('stroke-linecap', 'round');
  svg.setAttribute('stroke-linejoin', 'round');
  const path = document.createElementNS('http://www.w3.org/2000/svg', 'path');
  path.setAttribute('d', 'M3.5 8.5 6.5 11.5 12.5 4.5');
  svg.appendChild(path);
  return svg;
}

function buildInlineSubtaskForm(parentTask) {
  const form = document.createElement('form');
  form.className = 'inline-panel';

  const titleInput = document.createElement('input');
  titleInput.type = 'text';
  titleInput.placeholder = `New subtask under #${parentTask.id}...`;
  titleInput.required = true;
  titleInput.maxLength = 200;

  const dateInput = document.createElement('input');
  dateInput.type = 'date';

  const addBtn = document.createElement('button');
  addBtn.type = 'submit';
  addBtn.className = 'btn btn-primary btn-sm';
  addBtn.textContent = 'Add Subtask';

  const cancelBtn = document.createElement('button');
  cancelBtn.type = 'button';
  cancelBtn.className = 'btn btn-ghost btn-sm';
  cancelBtn.textContent = 'Cancel';
  cancelBtn.addEventListener('click', () => {
    state.inlineSubtaskParentId = null;
    renderTree();
  });

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const title = titleInput.value.trim();
    if (!title) return;
    try {
      const payload = await apiRequest('/api/tasks', {
        method: 'POST',
        body: JSON.stringify({
          title,
          dueDate: dateInput.value || null,
          parentId: parentTask.id
        })
      });
      state.inlineSubtaskParentId = null;
      state.collapsedIds.delete(parentTask.id);
      applyServerState(payload);
      showToast(`Added subtask #${payload.task.id} under #${parentTask.id}`);
    } catch (err) {
      await handleActionError(err);
    }
  });

  form.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') {
      state.inlineSubtaskParentId = null;
      renderTree();
    }
  });

  form.append(titleInput, dateInput, addBtn, cancelBtn);
  queueMicrotask(() => titleInput.focus());
  return form;
}

function buildInlineEditForm(task) {
  const form = document.createElement('form');
  form.className = 'inline-panel';

  const titleInput = document.createElement('input');
  titleInput.type = 'text';
  titleInput.value = task.title;
  titleInput.required = true;
  titleInput.maxLength = 200;

  const dateInput = document.createElement('input');
  dateInput.type = 'date';
  dateInput.value = task.dueDate || '';

  const saveBtn = document.createElement('button');
  saveBtn.type = 'submit';
  saveBtn.className = 'btn btn-primary btn-sm';
  saveBtn.textContent = 'Save';

  const cancelBtn = document.createElement('button');
  cancelBtn.type = 'button';
  cancelBtn.className = 'btn btn-ghost btn-sm';
  cancelBtn.textContent = 'Cancel';
  cancelBtn.addEventListener('click', () => {
    state.editingTaskId = null;
    renderTree();
  });

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const nextTitle = titleInput.value.trim();
    if (!nextTitle) return;
    try {
      const payload = await apiRequest(`/api/tasks/${task.id}`, {
        method: 'PATCH',
        body: JSON.stringify({
          title: nextTitle,
          dueDate: dateInput.value || null
        })
      });
      state.editingTaskId = null;
      applyServerState(payload);
      showToast(`Updated task #${task.id}`);
    } catch (err) {
      await handleActionError(err);
    }
  });

  form.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') {
      state.editingTaskId = null;
      renderTree();
    }
  });

  form.append(titleInput, dateInput, saveBtn, cancelBtn);
  queueMicrotask(() => titleInput.focus());
  return form;
}

function buildTaskBranch(task) {
  const branch = document.createElement('div');
  branch.className = 'task-branch';
  branch.setAttribute('role', 'treeitem');
  const hasChildren = task.subtasks && task.subtasks.length > 0;
  const isCollapsed = state.collapsedIds.has(task.id);
  if (hasChildren) {
    branch.setAttribute('aria-expanded', String(!isCollapsed));
  }

  const row = document.createElement('div');
  row.className = `task-row${task.completed ? ' is-completed' : ''}`;
  row.dataset.taskId = String(task.id);

  const main = document.createElement('div');
  main.className = 'task-main';

  if (hasChildren) {
    const collapseBtn = document.createElement('button');
    collapseBtn.type = 'button';
    collapseBtn.className = 'toggle-collapse';
    collapseBtn.setAttribute('aria-label', isCollapsed ? 'Expand subtasks' : 'Collapse subtasks');
    collapseBtn.textContent = isCollapsed ? '\u25B6' : '\u25BC';
    collapseBtn.addEventListener('click', () => {
      if (state.collapsedIds.has(task.id)) {
        state.collapsedIds.delete(task.id);
      } else {
        state.collapsedIds.add(task.id);
      }
      renderTree();
    });
    main.appendChild(collapseBtn);
  } else {
    const spacer = document.createElement('span');
    spacer.className = 'toggle-spacer';
    spacer.setAttribute('aria-hidden', 'true');
    main.appendChild(spacer);
  }

  const checkBtn = document.createElement('button');
  checkBtn.type = 'button';
  checkBtn.className = `task-check${task.completed ? ' is-checked' : ''}`;
  checkBtn.setAttribute('aria-label', `${task.completed ? 'Mark incomplete' : 'Mark complete'}: ${task.title}`);
  checkBtn.setAttribute('aria-pressed', String(task.completed));
  if (task.completed) {
    checkBtn.appendChild(createCheckIcon());
  }
  checkBtn.addEventListener('click', async () => {
    try {
      const nextCompleted = !task.completed;
      const payload = await apiRequest(`/api/tasks/${task.id}`, {
        method: 'PATCH',
        body: JSON.stringify({ completed: nextCompleted })
      });
      applyServerState(payload);
      showToast(nextCompleted ? `Marked #${task.id} complete` : `Reopened #${task.id}`);
    } catch (err) {
      await handleActionError(err);
    }
  });
  main.appendChild(checkBtn);

  const idSpan = document.createElement('span');
  idSpan.className = 'task-id';
  idSpan.textContent = `#${task.id}`;
  main.appendChild(idSpan);

  const titleSpan = document.createElement('span');
  titleSpan.className = 'task-title';
  titleSpan.textContent = task.title;
  main.appendChild(titleSpan);

  const badges = document.createElement('div');
  badges.className = 'badges';

  if (task.completed) {
    const doneBadge = document.createElement('span');
    doneBadge.className = 'badge badge-done';
    doneBadge.textContent = 'Done';
    badges.appendChild(doneBadge);
    if (task.dueDate) {
      const dateBadge = document.createElement('span');
      dateBadge.className = 'badge badge-date';
      dateBadge.textContent = task.dueDate;
      badges.appendChild(dateBadge);
    }
  } else if (task.dueDate) {
    const dueCategory = getDueCategory(task);
    const dateBadge = document.createElement('span');
    const cls = dueCategory === 'overdue'
      ? 'badge-overdue'
      : dueCategory === 'due-soon'
        ? 'badge-soon'
        : 'badge-date';
    dateBadge.className = `badge ${cls}`;
    dateBadge.textContent = formatDueText(task.dueDate, dueCategory);
    badges.appendChild(dateBadge);
  }

  if (task.totalInSubtree > 1) {
    const childCount = task.totalInSubtree - 1;
    const childIncomplete = task.incompleteInSubtree - (task.completed ? 0 : 1);
    const subBadge = document.createElement('span');
    subBadge.className = 'badge badge-subtree';
    subBadge.textContent = `${childIncomplete}/${childCount} subtasks open`;
    badges.appendChild(subBadge);
  }

  main.appendChild(badges);

  const actions = document.createElement('div');
  actions.className = 'task-actions';

  const addSubBtn = document.createElement('button');
  addSubBtn.type = 'button';
  addSubBtn.className = 'btn btn-ghost btn-sm';
  addSubBtn.textContent = '+ Subtask';
  addSubBtn.addEventListener('click', () => {
    state.editingTaskId = null;
    state.confirmDeleteId = null;
    state.inlineSubtaskParentId = state.inlineSubtaskParentId === task.id ? null : task.id;
    renderTree();
  });
  actions.appendChild(addSubBtn);

  const editBtn = document.createElement('button');
  editBtn.type = 'button';
  editBtn.className = 'btn btn-ghost btn-sm';
  editBtn.textContent = 'Edit';
  editBtn.addEventListener('click', () => {
    state.inlineSubtaskParentId = null;
    state.confirmDeleteId = null;
    state.editingTaskId = state.editingTaskId === task.id ? null : task.id;
    renderTree();
  });
  actions.appendChild(editBtn);

  if (state.confirmDeleteId === task.id) {
    const confirmBtn = document.createElement('button');
    confirmBtn.type = 'button';
    confirmBtn.className = 'btn btn-danger btn-sm';
    confirmBtn.textContent = hasChildren ? 'Delete All' : 'Confirm';
    confirmBtn.addEventListener('click', async () => {
      confirmBtn.disabled = true;
      try {
        const payload = await apiRequest(`/api/tasks/${task.id}`, { method: 'DELETE' });
        state.confirmDeleteId = null;
        applyServerState(payload);
        showToast(`Deleted task #${task.id}`);
      } catch (err) {
        confirmBtn.disabled = false;
        state.confirmDeleteId = null;
        await handleActionError(err);
      }
    });

    const cancelDelBtn = document.createElement('button');
    cancelDelBtn.type = 'button';
    cancelDelBtn.className = 'btn btn-ghost btn-sm';
    cancelDelBtn.textContent = 'Cancel';
    cancelDelBtn.addEventListener('click', () => {
      state.confirmDeleteId = null;
      renderTree();
    });

    actions.append(confirmBtn, cancelDelBtn);
  } else {
    const delBtn = document.createElement('button');
    delBtn.type = 'button';
    delBtn.className = 'btn btn-ghost btn-sm';
    delBtn.textContent = 'Delete';
    delBtn.addEventListener('click', async () => {
      if (hasChildren) {
        state.confirmDeleteId = task.id;
        renderTree();
        return;
      }
      try {
        delBtn.disabled = true;
        const payload = await apiRequest(`/api/tasks/${task.id}`, { method: 'DELETE' });
        applyServerState(payload);
        showToast(`Deleted task #${task.id}`);
      } catch (err) {
        delBtn.disabled = false;
        await handleActionError(err);
      }
    });
    actions.appendChild(delBtn);
  }

  row.append(main, actions);
  branch.appendChild(row);

  if (state.editingTaskId === task.id) {
    branch.appendChild(buildInlineEditForm(task));
  }
  if (state.inlineSubtaskParentId === task.id) {
    branch.appendChild(buildInlineSubtaskForm(task));
  }

  if (hasChildren && !isCollapsed) {
    const childContainer = document.createElement('div');
    childContainer.className = 'task-children';
    childContainer.setAttribute('role', 'group');
    for (const child of task.subtasks) {
      childContainer.appendChild(buildTaskBranch(child));
    }
    branch.appendChild(childContainer);
  }

  return branch;
}

function renderTree() {
  const filtered = filterTree(state.tasks);
  els.taskTree.innerHTML = '';

  if (filtered.length === 0) {
    els.emptyState.hidden = false;
    if (state.tasks.length === 0) {
      els.emptyTitle.textContent = 'No tasks yet';
      els.emptySubtitle.textContent = 'Add a top-level task above to start building your study or project tree.';
    } else {
      els.emptyTitle.textContent = 'No matching tasks';
      els.emptySubtitle.textContent = 'Try clearing your search or switching the active filter.';
    }
    return;
  }

  els.emptyState.hidden = true;
  for (const root of filtered) {
    els.taskTree.appendChild(buildTaskBranch(root));
  }
}

function renderAll() {
  renderStats();
  renderParentSelect();
  renderTree();
}

els.createForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  setFormError('');

  const title = els.taskTitle.value.trim();
  if (!title) {
    setFormError('Please enter a task title.');
    return;
  }

  const parentId = els.taskParent.value ? Number(els.taskParent.value) : null;
  const dueDate = els.taskDue.value || null;

  try {
    const payload = await apiRequest('/api/tasks', {
      method: 'POST',
      body: JSON.stringify({ title, dueDate, parentId })
    });
    els.taskTitle.value = '';
    els.taskDue.value = '';
    if (parentId !== null) {
      state.collapsedIds.delete(parentId);
    }
    applyServerState(payload);
    showToast(`Added #${payload.task.id}: ${payload.task.title}`);
    els.taskTitle.focus();
  } catch (err) {
    setFormError(err.message);
  }
});

els.searchInput.addEventListener('input', () => {
  state.search = els.searchInput.value;
  renderTree();
});

for (const btn of els.filterButtons) {
  btn.addEventListener('click', () => {
    state.filter = btn.dataset.filter;
    for (const other of els.filterButtons) {
      const active = other === btn;
      other.classList.toggle('is-active', active);
      other.setAttribute('aria-selected', String(active));
    }
    renderTree();
  });
}

els.expandAllBtn.addEventListener('click', () => {
  state.collapsedIds.clear();
  renderTree();
});

els.collapseAllBtn.addEventListener('click', () => {
  state.collapsedIds = new Set(collectCollapsibleIds(state.tasks));
  renderTree();
});

els.reloadBtn.addEventListener('click', async () => {
  try {
    const payload = await apiRequest('/api/reload', { method: 'POST' });
    applyServerState(payload);
    showToast('Reloaded tasks from tasks.txt');
  } catch (err) {
    showToast(err.message);
  }
});

els.saveBtn.addEventListener('click', async () => {
  try {
    const payload = await apiRequest('/api/save', { method: 'POST' });
    applyServerState(payload);
    showToast('Saved tasks to tasks.txt');
  } catch (err) {
    showToast(err.message);
  }
});

async function init() {
  try {
    const payload = await apiRequest('/api/tasks');
    applyServerState(payload);
  } catch (err) {
    setFormError(`Could not load tasks: ${err.message}`);
  }
}

init();

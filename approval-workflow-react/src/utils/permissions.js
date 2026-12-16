/**
 * Which buttons may this user see on this request?
 *
 * The Stage 5 API does not send "allowedActions", so the UI mirrors the rules of
 * RequestService.java here - in ONE place. The server still checks every call:
 * if the UI is wrong, the API answers 400 / 403 and the page shows the message.
 *
 *   EDIT, SUBMIT  creator only, status DRAFT
 *   DELETE        creator or ADMIN, status DRAFT
 *   APPROVE, REJECT  REVIEWER or ADMIN, status PENDING or ESCALATED,
 *                    and if a reviewer is assigned: only that reviewer (or an ADMIN)
 *   ESCALATE      like APPROVE, but status PENDING and the SLA due date has passed
 *   ASSIGN        ADMIN (offered for PENDING and ESCALATED)
 *   CLOSE         ADMIN, status APPROVED or REJECTED
 *   ARCHIVE       ADMIN, status CLOSED and not archived yet
 */
export function allowedActions(request, user) {
  if (!request || !user) return [];
  const { status } = request;
  const isAdmin = user.role === 'ADMIN';
  const isReviewer = user.role === 'REVIEWER';
  const isCreator = request.createdBy?.userId === user.id;
  const reviewerOk = !request.assignedReviewer || isAdmin || request.assignedReviewer.userId === user.id;
  const slaPassed = request.sla?.dueAt != null && new Date(request.sla.dueAt) <= new Date();

  const actions = [];
  if (status === 'DRAFT' && isCreator) actions.push('EDIT', 'SUBMIT');
  if (status === 'DRAFT' && (isCreator || isAdmin)) actions.push('DELETE');
  if ((isReviewer || isAdmin) && reviewerOk && (status === 'PENDING' || status === 'ESCALATED')) actions.push('APPROVE', 'REJECT');
  if ((isReviewer || isAdmin) && reviewerOk && status === 'PENDING' && slaPassed) actions.push('ESCALATE');
  if (isAdmin && (status === 'PENDING' || status === 'ESCALATED')) actions.push('ASSIGN');
  if (isAdmin && (status === 'APPROVED' || status === 'REJECTED')) actions.push('CLOSE');
  if (isAdmin && status === 'CLOSED' && !request.archived) actions.push('ARCHIVE');
  return actions;
}

/** Actions that mean "this request is waiting for you" (the list shows a tag). */
export function needsMe(request, user) {
  return allowedActions(request, user).some((a) => ['SUBMIT', 'APPROVE', 'REJECT', 'ASSIGN'].includes(a));
}

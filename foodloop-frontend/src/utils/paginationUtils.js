export function getPaginationMeta(pagedResponse, fallbackPage = 0) {
  const safeFallbackPage =
    Number.isInteger(fallbackPage) && fallbackPage >= 0 ? fallbackPage : 0;
  const currentPage =
    Number.isInteger(pagedResponse?.page) && pagedResponse.page >= 0
      ? pagedResponse.page
      : safeFallbackPage;
  const totalPages =
    Number.isInteger(pagedResponse?.totalPages) && pagedResponse.totalPages >= 0
      ? pagedResponse.totalPages
      : 0;
  const totalElements =
    typeof pagedResponse?.totalElements === 'number' && pagedResponse.totalElements >= 0
      ? pagedResponse.totalElements
      : 0;

  const hasPrevious = currentPage > 0;
  const hasNext =
    totalPages > 0 && currentPage < totalPages - 1 && !Boolean(pagedResponse?.last);
  const shouldShowPagination = totalPages > 1 || currentPage > 0;

  return {
    currentPage,
    totalPages,
    totalElements,
    hasPrevious,
    hasNext,
    shouldShowPagination,
    displayTotalPages: Math.max(1, totalPages),
  };
}

export function resolveRecoveryPage(pagedResponse, requestedPage = 0) {
  if (!pagedResponse || typeof pagedResponse !== 'object') {
    return null;
  }

  const contentLength = Array.isArray(pagedResponse.content)
    ? pagedResponse.content.length
    : 0;
  const currentPage =
    Number.isInteger(pagedResponse.page) && pagedResponse.page >= 0
      ? pagedResponse.page
      : Number.isInteger(requestedPage) && requestedPage >= 0
        ? requestedPage
        : 0;
  const totalPages =
    Number.isInteger(pagedResponse.totalPages) && pagedResponse.totalPages >= 0
      ? pagedResponse.totalPages
      : 0;

  if (currentPage > 0 && contentLength === 0) {
    const targetPage = totalPages === 0 ? 0 : Math.max(0, totalPages - 1);
    if (targetPage < currentPage) {
      return targetPage;
    }
  }

  return null;
}

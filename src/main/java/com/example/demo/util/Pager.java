package com.example.demo.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.web.util.UriComponentsBuilder;

import jakarta.servlet.http.HttpServletRequest;

/**
 * View helper for a paged list: page numbers, "showing x–y of n", and links that
 * keep the current search filters. Used by templates/fragments/pager.html.
 */
public final class Pager {

	public static final int DEFAULT_SIZE = 20;

	private final Page<?> page;
	private final String path;
	private final Map<String, String[]> filters;

	private Pager(Page<?> page, String path, Map<String, String[]> filters) {
		this.page = page;
		this.path = path;
		this.filters = filters;
	}

	public static Pager of(Page<?> page, HttpServletRequest request) {
		// without the context path: templates wrap links in @{...}, which adds it back
		String path = request.getRequestURI().substring(request.getContextPath().length());
		Map<String, String[]> filters = new LinkedHashMap<>(request.getParameterMap());
		filters.remove("page");
		return new Pager(page, path, filters);
	}

	/** Clamp a requested page number to something valid. */
	public static int safePage(Integer page) {
		return page == null || page < 0 ? 0 : Math.min(page, 100_000);
	}

	/**
	 * True when a page past the end was asked for (e.g. after deleting the last row
	 * of the last page); the caller should redirect to {@link #url(int)} of the last page.
	 */
	public boolean isPastEnd() {
		return page.getNumber() > 0 && page.getNumberOfElements() == 0 && page.getTotalElements() > 0;
	}

	public String getLastUrl() {
		return build(getTotalPages() - 1);
	}

	/** Zero-based index of the page shown. */
	public int getIndex() {
		return page.getNumber();
	}

	public int getNumber() {
		return page.getNumber() + 1;
	}

	public int getTotalPages() {
		return Math.max(page.getTotalPages(), 1);
	}

	public long getTotalElements() {
		return page.getTotalElements();
	}

	/** 1-based position of the first row on this page (0 when empty). */
	public long getFrom() {
		return page.getTotalElements() == 0 ? 0 : page.getNumber() * (long) page.getSize() + 1;
	}

	public long getTo() {
		return page.getNumber() * (long) page.getSize() + page.getNumberOfElements();
	}

	public boolean isHasPrev() {
		return page.hasPrevious();
	}

	public boolean isHasNext() {
		return page.hasNext();
	}

	/** Zero-based page indexes to show as numbered links: the current one ±2, plus first and last. */
	public List<Integer> getWindow() {
		int last = getTotalPages() - 1;
		int cur = page.getNumber();
		List<Integer> out = new ArrayList<>();
		for (int i = 0; i <= last; i++) {
			if (i == 0 || i == last || Math.abs(i - cur) <= 2) {
				out.add(i);
			} else if (!out.isEmpty() && out.get(out.size() - 1) != -1) {
				out.add(-1); // gap marker, rendered as "…"
			}
		}
		return out;
	}

	/** Relative link to another page with the same filters. */
	public String url(int index) {
		return build(index);
	}

	/** Relative link to this exact page, for forms that should come back here. */
	public String getCurrent() {
		return build(page.getNumber());
	}

	private String build(int index) {
		UriComponentsBuilder b = UriComponentsBuilder.fromPath(path);
		filters.forEach((k, v) -> {
			for (String value : v) {
				if (value != null && !value.isEmpty()) {
					b.queryParam(k, value);
				}
			}
		});
		if (index > 0) {
			b.queryParam("page", index);
		}
		return b.build().encode().toUriString();
	}

	/**
	 * Use a returnTo value from a form only if it points back into the given admin list,
	 * so it can never send the browser to another site.
	 */
	public static String safeReturn(String returnTo, String listPath) {
		if (returnTo != null && (returnTo.equals(listPath) || returnTo.startsWith(listPath + "?"))
				&& !returnTo.contains("\\") && !returnTo.contains("\r") && !returnTo.contains("\n")) {
			return returnTo;
		}
		return listPath;
	}
}

package com.example.demo.jobs;

import org.springframework.stereotype.Component;

/**
 * DISABLED ON PURPOSE.
 *
 * This job used to run every minute and set every PENDING teacher note older than five minutes to
 * APPROVED. That silently bypassed the admin review step: any file a teacher uploaded became public
 * to students after five minutes whether or not an admin had looked at it.
 *
 * Notes must now be approved or rejected explicitly by an admin. The class is kept (with no
 * {@code @Scheduled} method) so that nothing referencing it breaks; it can be deleted later.
 */
@Component
public class NoteAutoApprovalJob {

	// intentionally empty: no automatic approval of teacher notes
}

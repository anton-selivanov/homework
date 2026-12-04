package com.homework.seed;

import com.homework.dto.seed.SeedResult;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;

/**
 * The runtime seed/drop of one seeder (seed package): a <b>run</b> seeds the sections the
 * package carries (in dependency order, one transaction → {@code specs.seed} stamp with
 * the package's id), and a <b>drop</b> delegates the FK-safe cascade to {@link SeedDrop}
 * (removing the content the {@link SeedFlagStamper} flagged under that id — questions,
 * errands, quizzes, posts/occasions, subjects, each domain service owning its
 * product/assignment row's removal). The seeders are person-first, so the seeded accounts
 * land in {@code person} directly.
 *
 * <p>
 * <b>Drop scope:</b> content only. Accounts (the {@code person} rows) are never flagged
 * by the stamp and are never removed; append-only {@code record} rows survive as history,
 * mirroring what a regular content deletion leaves behind.
 */
@Service
public class SeedService {

	private static final Logger log = LoggerFactory.getLogger(SeedService.class);

	private final TransactionTemplate transactionTemplate;

	private final UserSeeder userSeeder;

	private final SubjectSeeder subjectSeeder;

	private final PostSeeder postSeeder;

	private final BookSeeder bookSeeder;

	private final MediaSeeder mediaSeeder;

	private final OccasionSeeder occasionSeeder;

	private final ErrandSeeder errandSeeder;

	private final QuizPoolSeeder quizPoolSeeder;

	private final CommentSeeder commentSeeder;

	private final ReportSeeder reportSeeder;

	private final SeedFlagStamper seedFlagStamper;

	private final AuditService auditService;

	/**
	 * The drop cascade: the FK-safe removal of the {@code specs.seed}-flagged content,
	 * each domain service owning its row's removal (the seed layer never touches the
	 * tables directly).
	 */
	private final SeedDrop seedDrop;

	public SeedService(TransactionTemplate transactionTemplate, UserSeeder userSeeder, SubjectSeeder subjectSeeder,
			PostSeeder postSeeder, BookSeeder bookSeeder, MediaSeeder mediaSeeder, OccasionSeeder occasionSeeder,
			ErrandSeeder errandSeeder, QuizPoolSeeder quizPoolSeeder, CommentSeeder commentSeeder,
			ReportSeeder reportSeeder, SeedFlagStamper seedFlagStamper, AuditService auditService, SeedDrop seedDrop) {
		this.transactionTemplate = transactionTemplate;
		this.userSeeder = userSeeder;
		this.subjectSeeder = subjectSeeder;
		this.postSeeder = postSeeder;
		this.bookSeeder = bookSeeder;
		this.mediaSeeder = mediaSeeder;
		this.occasionSeeder = occasionSeeder;
		this.errandSeeder = errandSeeder;
		this.quizPoolSeeder = quizPoolSeeder;
		this.commentSeeder = commentSeeder;
		this.reportSeeder = reportSeeder;
		this.seedFlagStamper = seedFlagStamper;
		this.auditService = auditService;
		this.seedDrop = seedDrop;
	}

	/**
	 * Runs one seeder (the admin's per-seeder surface): seeds only the sections the
	 * package carries, in dependency order, inside a single transaction (a failure rolls
	 * back the whole seeder and stamps nothing), then flags the created rows with the
	 * package's id and audits.
	 */
	public SeedResult run(SeedPackage pkg, Path packageDir) {
		SeedData data = pkg.data();
		transactionTemplate.executeWithoutResult(status -> {
			try {
				if (data.users() != null && !data.users().isEmpty()) {
					userSeeder.seedUsers(data.users());
				}
				if (data.subjects() != null) {
					subjectSeeder.seed(data.subjects());
				}
				if (data.posts() != null) {
					postSeeder.seed(data.posts());
				}
				if (data.book() != null) {
					bookSeeder.seed(data.book());
				}
				// Media after posts and the book: the @media:<token>@ placeholders live
				// in
				// their bodies, so the referencing posts must exist before they resolve.
				if (data.media() != null && !data.media().isEmpty()) {
					mediaSeeder.seed(packageDir, data.media());
				}
				if (data.occasions() != null) {
					occasionSeeder.seed(data.occasions());
				}
				if (data.errands() != null) {
					errandSeeder.seed(data.errands());
				}
				if (data.quizzes() != null) {
					quizPoolSeeder.seed(data.quizzes());
				}
				// Comments last among the content: their parent (a post, or an earlier
				// comment) must already exist for the [Re] link to resolve.
				if (data.comments() != null && !data.comments().isEmpty()) {
					commentSeeder.seed(data.comments());
				}
				// Autoreports run after every other section, so each report mirrors the
				// errand's final seeded state (its checklist / scores / streak).
				if (data.errands() != null) {
					reportSeeder.seed(data.errands());
				}

			}
			catch (Exception e) {
				status.setRollbackOnly();
				throw new IllegalStateException("Seeding failed", e);
			}
		});
		long rows = seedFlagStamper.stamp(data, new SeedFlagSpec("package", pkg.id()));
		auditService.log(AuditAction.SEED_RUN, "Seeded seeder '" + pkg.id() + "': " + rows + " row(s) flagged");
		log.info("Seeder '{}' run: {} row(s) seeded/flagged", pkg.id(), rows);
		return new SeedResult("seed", rows);
	}

	/**
	 * How many rows one seeder's content occupies right now (its
	 * {@code specs.seed}-flagged rows — 0 when it seeded nothing, or only accounts, which
	 * are never flagged or dropped). The admin's seeders card shows this as the
	 * per-seeder "seeded" state and gates the drop on it.
	 */
	public long seededRows(String id) {
		return seedDrop.count(id);
	}

	/**
	 * How many of a seeder's accounts already exist — its "seeded" user state. Accounts
	 * are never flagged (and a drop never removes them), so presence IS the state: the
	 * seeder's contract is "these logins exist".
	 */
	public long seededUsers(SeedPackage pkg) {
		return userSeeder.existingUsers(pkg.data().users());
	}

	/**
	 * Drops one seeder's content (the admin's per-seeder surface): the flagged rows whose
	 * {@code specs.seed.file} matches the id, in the FK-safe order — never the accounts.
	 */
	public SeedResult drop(String id) {
		long rows = seedDrop.drop(id);
		if (rows > 0) {
			auditService.log(AuditAction.SEED_DROP, "Dropped seeder '" + id + "': " + rows + " row(s) removed");
		}
		log.info("Seeder '{}' drop: {} row(s) removed", id, rows);
		return new SeedResult("drop", rows);
	}

}

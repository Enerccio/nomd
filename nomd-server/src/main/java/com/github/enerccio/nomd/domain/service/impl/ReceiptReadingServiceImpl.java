package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.assistant.ReceiptPictures;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.ReceiptReadingService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.loc.NM_L;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Nothing here holds a transaction: a receipt is read for a minute or more; each write is one of {@link ReceiptService}'s. */
@NoTx
public class ReceiptReadingServiceImpl implements ReceiptReadingService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptReadingServiceImpl.class);

    private static final int MAX_ERROR = 500;

    @Autowired
    private User currentUser;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private Localization loc;

    /** The receipts of a user to be read, by their uuid, the one being read among them; one worker each. */
    private static final class Queue {
        private final LinkedHashSet<String> waiting = new LinkedHashSet<>();
        private String running;
        private boolean working;
    }

    private final Map<Long, Queue> queues = new ConcurrentHashMap<>();

    @Override
    public Receipt add(List<ReceiptService.NewFile> files, String key) throws Exception {
        Receipt receipt = receiptService.add(files, key);
        if (receipt.getStatus() == ReceiptStatus.WAITING && !receipt.isDeleted()) {
            schedule(receipt.getUuid());
        }
        return receipt;
    }

    @Override
    public Receipt read(Receipt receipt) throws Exception {
        Receipt current = receiptService.receipt(receipt.getUuid());
        if (current.getFiles().isEmpty()) {
            throw new IllegalArgumentException("The receipt has no photo and no PDF to read");
        }
        if (!current.getStatus().isReading()) {
            current = receiptService.reading(current, ReceiptStatus.WAITING, null);
        }
        schedule(current.getUuid());
        return current;
    }

    @Override
    public void resume() throws Exception {
        for (Receipt receipt : receiptService.open()) {
            if (receipt.getStatus().isReading()) {
                schedule(receipt.getUuid());
            }
        }
    }

    /** Has the receipt read on the user's worker, which is started when there is none. */
    private void schedule(String uuid) {
        Queue queue = queues.computeIfAbsent(currentUser.getId(), _ -> new Queue());
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        synchronized (queue) {
            if (uuid.equals(queue.running)) {
                return;
            }
            queue.waiting.add(uuid);
            if (!queue.working) {
                queue.working = true;
                Thread.ofVirtual().name("receipts-" + currentUser.getId()).start(() -> {
                    try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                        work(queue);
                    } finally {
                        synchronized (queue) {
                            queue.working = false;
                            queue.running = null;
                        }
                    }
                });
            }
        }
    }

    private void work(Queue queue) {
        while (true) {
            synchronized (queue) {
                queue.running = null;
                if (queue.waiting.isEmpty()) {
                    queue.working = false;
                    return;
                }
                queue.running = queue.waiting.removeFirst();
            }
            readFiles(queue.running);
        }
    }

    private void readFiles(String uuid) {
        try {
            Receipt receipt = receiptService.findForUser(uuid);
            if (receipt == null || receipt.isDeleted() || !receipt.getStatus().isReading()) {
                return;
            }
            LLMChatMessage message = message(receipt);
            AI ai = assistantService.model(AssistantTask.RECEIPTS);
            if (ai == null) {
                throw new IllegalArgumentException(loc.getValue(NM_L.ERROR_NO_MODEL));
            }
            if (message.getAttachments() != null && !message.getAttachments().isEmpty() && !ai.isMultimodal()) {
                throw new IllegalArgumentException(loc.getValue(NM_L.ERROR_MODEL_NOT_MULTIMODAL).formatted(ai.getName()));
            }
            receiptService.reading(receipt, ReceiptStatus.RUNNING, null);
            DiaryAssistantService.ReceiptAnswer read = assistantService.readReceipt(ai, message,
                    new DiaryAssistantService.ReceiptMemory() {
                        @Override
                        public List<ReceiptLine> remember(String shop, List<ReceiptLine> lines) throws Exception {
                            List<ReceiptLine> known = new ArrayList<>();
                            for (ReceiptLine line : lines) {
                                known.add(receiptService.remember(shop, line));
                            }
                            return known;
                        }

                        @Override
                        public List<ReceiptService.Scanned> scanned(LocalDate day, LocalTime time) throws Exception {
                            return receiptService.scanned(day, time);
                        }
                    }, (name, arguments) -> { }, () -> false);
            if (receiptService.findForUser(uuid) == null) {
                // deleted meanwhile
                return;
            }
            if (read.head() == null) {
                receiptService.reading(receipt, ReceiptStatus.FAILED, StringUtils.abbreviate(StringUtils.defaultIfBlank(
                        read.text(), loc.getValue(NM_L.ERROR_RECEIPT_NOT_READ)), MAX_ERROR));
                return;
            }
            receiptService.keep(receipt, read.head(), read.lines(), read.text());
        } catch (Exception e) {
            log.warn("A receipt could not be read", e);
            String message = StringUtils.abbreviate(InferenceErrors.messageOf(loc, e), MAX_ERROR);
            try {
                Receipt receipt = receiptService.findForUser(uuid);
                if (receipt != null && !receipt.isDeleted()) {
                    receiptService.reading(receipt, ReceiptStatus.FAILED, message);
                }
            } catch (Exception gone) {
                log.warn("The failure could not be kept: {}", gone.toString());
            }
        }
    }

    /** The receipt for the model: its photos in their order (a long one in pieces), the text of a PDF. */
    private LLMChatMessage message(Receipt receipt) throws Exception {
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, "");
        List<Documents.Document> documents = new ArrayList<>();
        StringBuilder words = new StringBuilder("The receipt.");
        int photo = 0;
        for (Resource file : receiptService.files(receipt)) {
            byte[] data = resourceService.getResourceData(file);
            if (Documents.isPdf(data)) {
                documents.add(Documents.read(file.getOriginalName() == null ? "receipt.pdf" : file.getOriginalName(), data));
                continue;
            }
            photo++;
            List<byte[]> pieces = ReceiptPictures.pieces(data);
            if (pieces.size() > 1) {
                words.append(" Photo ").append(photo).append(" is long: it comes in ").append(pieces.size())
                        .append(" pieces from top to bottom, each beginning with the last lines of the one before.");
            }
            for (int i = 0; i < pieces.size(); i++) {
                message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", "photo-" + photo
                        + (pieces.size() > 1 ? "-" + (i + 1) : "") + ".jpg", pieces.get(i)));
            }
        }
        if (photo == 0 && documents.isEmpty()) {
            throw new IllegalArgumentException("The receipt's photos are gone");
        }
        if (photo > 1) {
            words.append(" The ").append(photo).append(" photos are parts of one receipt, in their order.");
        }
        message.setContent(words.toString());
        Documents.addTo(message, documents);
        return message;
    }
}

/*
 * Copyright (C) 2001-2026 Food and Agriculture Organization of the
 * United Nations (FAO-UN), United Nations World Food Programme (WFP)
 * and United Nations Environment Programme (UNEP)
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or (at
 * your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301, USA
 *
 * Contact: Jeroen Ticheler - FAO - Viale delle Terme di Caracalla 2,
 * Rome - Italy. email: geonetwork@osgeo.org
 */

package jeeves.transaction;

import org.junit.Before;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class BatchTransactionalProcessorTest {

    private PlatformTransactionManager transactionManager;
    private ApplicationContext context;
    private final List<TransactionStatus> statuses = new ArrayList<>();

    @Before
    public void setUp() {
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenAnswer(inv -> {
            TransactionStatus status = new SimpleTransactionStatus(true);
            statuses.add(status);
            return status;
        });
        context = mock(ApplicationContext.class);
        when(context.getBean(PlatformTransactionManager.class)).thenReturn(transactionManager);
    }

    @Test
    public void commitsOneTransactionPerBatch() throws Exception {
        List<Integer> processed = new ArrayList<>();
        new BatchTransactionalProcessor<Integer>("test", context).setBatchSize(2)
            .process(Arrays.asList(1, 2, 3, 4, 5), processed::add);

        assertEquals(Arrays.asList(1, 2, 3, 4, 5), processed);
        verify(transactionManager, times(3)).commit(any());
        verify(transactionManager, never()).rollback(any());
    }

    @Test
    public void rollbackOnlyBatchFailsAndStopsProcessing() throws Exception {
        List<Integer> processed = new ArrayList<>();
        try {
            new BatchTransactionalProcessor<Integer>("test", context).setBatchSize(2)
                .process(Arrays.asList(1, 2, 3, 4, 5), item -> {
                    processed.add(item);
                    if (item == 3) {
                        // Simulates an error caught by the item processor after it marked the transaction
                        statuses.get(statuses.size() - 1).setRollbackOnly();
                    }
                });
            fail("Expected IllegalStateException");
        } catch (IllegalStateException expected) {
            // ok
        }

        assertEquals(Arrays.asList(1, 2, 3, 4), processed);
        verify(transactionManager, times(1)).commit(any());
        verify(transactionManager, times(1)).rollback(any());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonPositiveBatchSize() {
        new BatchTransactionalProcessor<Integer>("test", context).setBatchSize(0);
    }

    @Test
    public void failureCallbackGetsOnlyTheFailedBatch() throws Exception {
        List<List<Integer>> failedBatches = new ArrayList<>();
        try {
            new BatchTransactionalProcessor<Integer>("test", context).setBatchSize(2)
                .process(Arrays.asList(1, 2, 3, 4, 5), item -> {
                    if (item == 3) {
                        throw new RuntimeException("boom");
                    }
                }, failedBatches::add);
            fail("Expected the batch exception to be rethrown");
        } catch (RuntimeException expected) {
            assertEquals("boom", expected.getMessage());
        }

        assertEquals(Arrays.asList(Arrays.asList(3, 4)), failedBatches);
    }

    @Test
    public void failureCallbackErrorIsSuppressed() throws Exception {
        try {
            new BatchTransactionalProcessor<Integer>("test", context)
                .process(Arrays.asList(1), item -> {
                    throw new RuntimeException("boom");
                }, batch -> {
                    throw new RuntimeException("callback");
                });
            fail("Expected the batch exception to be rethrown");
        } catch (RuntimeException expected) {
            assertEquals("boom", expected.getMessage());
            assertEquals("callback", expected.getSuppressed()[0].getMessage());
        }
    }

    @Test
    public void readOnlyBatchesAreRolledBack() throws Exception {
        new BatchTransactionalProcessor<Integer>("test", context).setBatchSize(2).setReadOnly(true)
            .process(Arrays.asList(1, 2, 3), item -> {
            });

        verify(transactionManager, times(2)).getTransaction(argThat(TransactionDefinition::isReadOnly));
        verify(transactionManager, never()).commit(any());
        verify(transactionManager, times(2)).rollback(any());
    }
}

---
title: Reproduce Race Conditions
slug: race_conditions.html
---

A simple tool to reproduce some common race conditions such as deadlocks in automated tests.
Whenever multiple coroutines or threads mutate shared state, there is a possibility of race conditions.
In many common cases this tool allows to reproduce them easily.
<br/>
Suppose, for example, that two threads or coroutins are acquiring exclusive locks on the same two resources in different order:

| Thread 1        | Thread 2        |
|-----------------|-----------------|
| Lock Resource A | Lock Resource B |
| Lock Resource B | Lock Resource A |

If we are continuously running these two functions in parallel, eventually there should be deadlocks, but we don't know when exactly. With the help of `runInParallel` we can reliably reproduce the deadlock every time we run the following code:

```kotlin
  runInParallel({ runner: ParallelRunner ->
    lockResourceA()
    runner.await()
    lockResourceB()
  },
    { runner: ParallelRunner ->
      lockResourceB()
      runner.await()
      lockResourceA()
    }
  )
```

Let's discuss a few more advanced scenarios where reproducing race conditions comes very handy.
<br/>
Suppose, for instance, that the following code runs without any synchronization concurrently:

```kotlin
if(canRunTask()) {
    runTask()
}
```

Without concurrency, this code will always run correctly. Let us reproduce concurrency as follows:

```kotlin
   private data class Box(val maxCapacity: Int) {
      private val items = mutableListOf<String>()

      fun addItem(item: String) = items.add(item)

      fun hasCapacity() = items.size < maxCapacity

      fun items() = items.toList()
   }

(snip)

"two tasks share one mutable state, both make the same decision at the same time" {
  val box = Box(maxCapacity = 2)
  box.addItem("apple")
  runInParallel({ runner: ParallelRunner ->
    val hasCapacity = box.hasCapacity()
    runner.await()
    if(hasCapacity) {
      box.addItem("banana")
    }
  },
    { runner: ParallelRunner ->
      val hasCapacity = box.hasCapacity()
      runner.await()
      if(hasCapacity) {
        box.addItem("orange")
      }
    }
  )
  // capacity is exceeded as a result of race condition
  box.items() shouldContainExactlyInAnyOrder listOf("apple", "banana", "orange")
}

```

For another example, suppose that we need to reproduce a deadlock between two threads that are trying to modify two Postgres tables in different order.

| Orders       | Items        |
|--------------|--------------|
| Thread 1     | Thread 2     |
| Lock Order 1 |              |
|              | Lock Item 2  |
| Lock Item 2  |              |
|              | Lock Order 1 |

A brute force approach would be to run this scenario many times, hoping that eventually we shall reproduce the deadlock. Eventually this should work, but we shall have to spend some time setting up the test, and we might have to wait until it does reproduce.
<br/>
<br/>
Kotest's `runInParallel` makes the task much easier, and the deadlock is reproduced on the first attempt. The following code shows how to do this, assuming that `executeSql` function is implemented and does execute SQL.
Both threads do the following:
* begin a transaction
* update one table
* wait for the other thread to complete its first update
* try to update the other table

This is a textbook scenario of a deadlock, and it is reliably reproduced every time we run this code. All the busywork of setting up threads and synchronizing them is handled by `runInParallel`.

```kotlin
// Prerequisites:
executeSql(
  "DROP TABLE IF EXISTS test0",
  "DROP TABLE IF EXISTS test1",
  "SELECT 1 AS id, 'green' AS color INTO test0",
  "SELECT 1 AS id, 'yellow' AS color INTO test1",
)

// reproduce a deadlock

var successCount = 0
var thrownExceptions = mutableListOf<Throwable>()
runInParallel(
  { runner ->
    try {
      executeSql(jdbi, "UPDATE test0 SET color = 'blue' WHERE id = 1")
      jdbi.useTransaction<Exception> { handle ->
        handle.execute("UPDATE test0 SET color = 'blue' WHERE id = 1")
        runner.await() // wait for the other thread to do its thing
        handle.execute("UPDATE test1 SET color = 'purple' WHERE id = 1")
        successCount++
      }
    } catch (ex: Throwable) {
      thrownExceptions.add(ex)
    }
  },
  { runner ->
    try {
      jdbi.useTransaction<Exception> { handle ->
        handle.execute("UPDATE test1 SET color = 'blue' WHERE id = 1")
        runner.await() // wait for the other thread to do its thing
        handle.execute("UPDATE test0 SET color = 'purple' WHERE id = 1")
        successCount++
      }
    } catch (ex: Throwable) {
      thrownExceptions.add(ex)
    }
  }
)
successCount shouldBe 1
thrownExceptions shouldHaveSize 1
isDeadlock(thrownExceptions[0]) shouldBe true

```
<br/>
Finally, let's use `parallelRunner` to demostrate that mocking a static function such as `LocalDateTime.now()` in one test can affect completely different tests running in parallel:

```kotlin
runInParallel(
{ runner: ParallelRunner ->
    timedPrint("Before mock on same thread: ${LocalDateTime.now().toString()}")
    runner.await()
    mockkStatic(LocalDateTime::class)
    val localTime = LocalDateTime.of(2022, 4, 27, 12, 34, 56)
    every { LocalDateTime.now(any<Clock>()) } returns localTime
    runner.await()
    timedPrint("After mock on same thread: ${LocalDateTime.now().toString()}")
},
{ runner: ParallelRunner ->
        timedPrint("Before mock on other thread: ${LocalDateTime.now().toString()}")
        runner.await()
        runner.await()
        timedPrint("After mock on other thread: ${LocalDateTime.now().toString()}")
    }
)

// the output from both threads shows the same mocked output:

Time: 2023-05-12T13:14:07.815923, Thread: 51, Before mock on other thread: 2023-05-12T13:14:07.737748
Time: 2023-05-12T13:14:07.816011, Thread: 50, Before mock on same thread: 2023-05-12T13:14:07.737736
Time: 2022-04-27T12:34:56, Thread: 51, After mock on other thread: 2022-04-27T12:34:56
Time: 2022-04-27T12:34:56, Thread: 50, After mock on same thread: 2022-04-27T12:34:56
```

### Timeouts

`runner.await()` waits for every task to reach the same point. By default it gives up after 1 second and throws a
`TimeoutException`, which breaks the barrier for the other waiting tasks, so they throw a `BrokenBarrierException`.
If your tasks do slow work before calling `await()`, such as I/O or database calls, pass a longer timeout in
milliseconds (available from Kotest 6.3):

```kotlin
runInParallel(
  5000L,
  { runner -> repository.save(order); runner.await(); service.process(order.id) },
  { runner -> repository.save(item); runner.await(); service.process(item.id) },
)
```

### Exceptions thrown by tasks

Since Kotest 6.3, if any task throws, `runInParallel` waits for all tasks to finish and then re-throws the failure, so
the test fails with the real cause. This includes failed assertions, for example `shouldBe` inside a task.
Before 6.3, exceptions thrown by tasks were only printed to standard error and `runInParallel` returned normally.

When more than one task fails, the first failure by task order is thrown, and the others are attached to it as
suppressed exceptions. Barrier failures (`TimeoutException`, `BrokenBarrierException`) are usually caused by another
task failing before it reached `await()`, so any other failure is thrown in preference to them.

If you expect a task to throw, as in the deadlock example above, catch the exception inside the task.

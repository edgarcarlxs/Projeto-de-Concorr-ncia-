import support.Bus;
import support.Person;
import support.BusStopWindow;

import java.awt.*;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.Condition;
import static java.lang.Thread.sleep;

@SuppressWarnings({"BusyWait", "CallToPrintStackTrace"})
public class BusStopSimulator {
    // variáveis de região critica geral (comum a todas as threads)
    private List<Person> pessoas = new ArrayList<>();
    private List<Person> peopleOnStop = new ArrayList<>();
    private List<Bus> buses = new ArrayList<>();
    private BusStopWindow window;
    private boolean running = false;

    private final List<Person> pessoasEsperando = new ArrayList<>();
    private Bus onibusNoPonto = null;
    private final Lock pontoLock = new ReentrantLock();
    private final Condition pontoCondition = pontoLock.newCondition();

    private final Lock lock = new ReentrantLock();
    private final Condition condition = lock.newCondition();

    private final ActionListener buttonListenerPlayPause = e -> {
        lock.lock();
        try {
            running = !running;
            if (running) {
                condition.signalAll();
            }
            window.setEnabledPlayButton(!running); // estado de botão para play
            window.setEnabledStopButton(running); // estado de botão para stop
        } finally {
            lock.unlock();
        }
    };

    private final ActionListener buttonListenerStop = e -> {
        lock.lock();
        try {
            running = false; // pausa a simulação
            window.setEnabledPlayButton(true); // habilita
            window.setEnabledStopButton(false); // desabilita
        } finally {
            lock.unlock();
        }
    };

    public BusStopSimulator() {
        EventQueue.invokeLater(() -> {
            window = new BusStopWindow(
                    "BUS STOP",
                    buttonListenerPlayPause,
                    buttonListenerStop
            );
            window.setEnabledPlayButton(true);
            window.setEnabledStopButton(false);
        });

        // Thread referente a pessoas
        new Thread(() -> {
            while (true) {
                lock.lock();
                try {
                    while (!running) {
                        condition.await();
                    }
                } catch (InterruptedException e) {
                    e.printStackTrace();
                } finally {
                    lock.unlock();
                }

                try {
                    sleep(1200); // cria pessoas a cada 1.2 segundos
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }

                lock.lock();
                try {
                    if (running && window != null) {
                        Person person = window.createPerson();
                        pessoas.add(person);
                        System.out.println("Pessoa criada!");

                        new Thread(() -> {
                            while (!person.isOnBusStop()) {
                                lock.lock();
                                try {
                                    if (!running) {
                                        condition.await();
                                    }
                                } catch (InterruptedException e) {
                                    e.printStackTrace();
                                } finally {
                                    lock.unlock();
                                }

                                person.setWalking();

                                while (!person.checkBusStop()) {
                                    person.setWalking(); // pessoas começa a caminhar
                                    try {
                                        sleep(100);  // tempo para verificar
                                    } catch (InterruptedException e) {
                                        e.printStackTrace();
                                    }
                                }
                                person.setWalking(); // finaliza a caminhanda

                                pontoLock.lock();
                                try {
                                    pessoasEsperando.add(person);
                                    pontoCondition.signalAll();
                                } finally {
                                    pontoLock.unlock();
                                }
                            }
                        }).start();
                    }
                } finally {
                    lock.unlock();
                }
            }
        }).start();

        // Criação do ônibus
        new Thread(() -> {
            while (true) {
                lock.lock();
                try {
                    while (!running) {
                        condition.await();
                    }
                } catch (InterruptedException e) {
                    e.printStackTrace();
                } finally {
                    lock.unlock();
                }

                try {
                    sleep(4000); //criando ônibus a cada 4 segunods
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }

                lock.lock();
                try {
                    if (running && window != null) {
                        Bus bus = window.createBus(20);
                        buses.add(bus);
                        new Thread(() -> {
                            while (!bus.reachedEndOfScreen()) {
                                if (bus.checkBusIsOnSemaphore() && window.getSemaphoreState() == 2) {
                                    while (window.getSemaphoreState() == 2) {
                                        try {
                                            sleep(100);
                                        } catch (InterruptedException e) {
                                            e.printStackTrace();
                                        }
                                    }
                                }

                                pontoLock.lock();
                                try {
                                    if (bus.checkBusStop() && onibusNoPonto == null && !pessoasEsperando.isEmpty()) {
                                        onibusNoPonto = bus;
                                        System.out.println("Ônibus " + bus.hashCode() + " parou no ponto");
                                        while (bus.getPassengers().size() < 20 && !pessoasEsperando.isEmpty()) { // ônibus deve caber até 20 pessoas
                                            Person p = pessoasEsperando.remove(0);
                                            bus.addPassenger(p);
                                            window.removePerson(p);
                                            System.out.println("Pessoa " + p.hashCode() + " embarcou no ônibus " + bus.hashCode());
                                            try {
                                                sleep(300);
                                            } catch (InterruptedException e) {
                                                e.printStackTrace();
                                            }
                                        }
                                        onibusNoPonto = null;
                                        pontoCondition.signalAll();
                                    }
                                } finally {
                                    pontoLock.unlock();
                                }

                                bus.stepBus();
                                try {
                                    sleep(5);
                                } catch (InterruptedException e) {
                                    e.printStackTrace();
                                }
                            }

                            lock.lock();
                            try {
                                window.removeBus(bus);
                                buses.remove(bus);
                            } finally {
                                lock.unlock();
                            }
                        }).start();
                    }
                } finally {
                    lock.unlock();
                }
            }
        }).start();
    }

    public List<Bus> getBuses() {
        return new ArrayList<>(buses);
    }

    public static void main(String[] args) {
        new BusStopSimulator();
    }
}

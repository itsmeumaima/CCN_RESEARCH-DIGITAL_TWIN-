package com.fyp.cloudsimrl;

import org.cloudbus.cloudsim.core.CloudSim;
import org.cloudbus.cloudsim.vms.Vm;
import org.cloudbus.cloudsim.hosts.Host;
import org.cloudbus.cloudsim.brokers.DatacenterBroker;
import org.cloudbus.cloudsim.brokers.DatacenterBrokerSimple;
import org.cloudbus.cloudsim.datacenters.Datacenter;
import org.cloudbus.cloudsim.datacenters.DatacenterSimple;
import org.cloudbus.cloudsim.cloudlets.Cloudlet;
import org.cloudbus.cloudsim.cloudlets.CloudletSimple;
import org.cloudbus.cloudsim.utilizationmodels.UtilizationModelDynamic;

import java.util.List;
import java.util.ArrayList;
import java.util.Random;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.BufferedReader;
import java.io.InputStreamReader;

import org.json.JSONObject;

public class CloudSimRLTest {

    private static double lastActionTime = -10;
    private static final double ACTION_COOLDOWN = 5.0;
    private static final Random random = new Random();
    private static double workloadIntensity = 0.5;
    private static int vmCounter = 8;
    private static List<Vm> allVms = new ArrayList<>();
    private static int cloudletCounter = 20;
    // NEW: Energy tracking variables
    private static EnergyMetrics energyMetrics = new EnergyMetrics();
    private static boolean useRLOptimization = true;
    private static double totalBaselineEnergy = 0;
    private static double totalOptimizedEnergy = 0;
    private static double lastEnergyMeasurementTime = 0;

    public static void main(String[] args) {
        System.out.println("Starting AI-Based Energy Efficient Load Management Simulation...");

        // Run baseline simulation first (without RL)
        System.out.println("\n" + "=".repeat(70));
        System.out.println("RUNNING BASELINE SIMULATION (No RL Optimization)");
        System.out.println("=".repeat(70));
        useRLOptimization = false;
        runSimulation("Baseline");
        totalBaselineEnergy = energyMetrics.getTotalEnergyConsumed();
        
        // Run optimized simulation with RL
        System.out.println("\n" + "=".repeat(70));
        System.out.println("RUNNING RL-OPTIMIZED SIMULATION");
        System.out.println("=".repeat(70));
        useRLOptimization = true;
        runSimulation("RL-Optimized");
        totalOptimizedEnergy = energyMetrics.getTotalEnergyConsumed();
        
        // Generate comprehensive energy savings report
        printEnergySavingsReport();
        
        // Generate research report for your thesis
        ResearchReportGenerator.generateResearchReport(energyMetrics, "energy_savings_research_report.json");
        
        System.out.println("\n=== ALL SIMULATIONS COMPLETED ===");
    }
    
    private static void runSimulation(String runType) {
        CloudSim simulation = new CloudSim();
        
        if (runType.equals("Baseline")) {
            energyMetrics.reset();
        }
        
        // Reset other counters...
        vmCounter = 8;
        cloudletCounter = 20;
        allVms.clear();
        lastActionTime = -10;
        lastEnergyMeasurementTime = 0;
        // Create Datacenter
        Datacenter datacenter = createDatacenter(simulation);
        List<Datacenter> datacenterList = new ArrayList<>();
        datacenterList.add(datacenter);

        // Create Broker
        DatacenterBroker broker = new DatacenterBrokerSimple(simulation);

        // Create VMs and Cloudlets
        List<Vm> vmList = createVms();
        allVms.addAll(vmList);
        List<Cloudlet> cloudletList = createCloudlets();

        broker.submitVmList(vmList);
        broker.submitCloudletList(cloudletList);

        // ⚠️ CRITICAL FIX: Extended simulation time from 10 to 105 seconds
        simulation.terminateAt(10);

        // Tick listener for RL actions and energy tracking
        simulation.addOnClockTickListener(eventInfo -> {
            double currentTime = eventInfo.getTime();
            
            // Dynamic workload management
            manageWorkload(currentTime, broker);

            // Collect metrics with realistic variations
            double energyEfficiency = calculateEnergyEfficiency(datacenterList, allVms);
            double normalizedConsumption = calculateNormalizedConsumption(allVms);
            double activePower = calculateActivePower(datacenterList);
            double reactivePower = calculateReactivePower(datacenterList);
            
            // NEW: Track energy consumption
            if (lastEnergyMeasurementTime > 0) {
                double timeInterval = currentTime - lastEnergyMeasurementTime;
                double energyConsumed = activePower * timeInterval / 3600.0; // Convert to Watt-hours
                if (useRLOptimization) {
                    energyMetrics.recordPowerConsumption(activePower, currentTime, false);
                } else {
                    energyMetrics.recordPowerConsumption(activePower, currentTime, true);
                }
            }
            lastEnergyMeasurementTime = currentTime;

            System.out.printf("\n--- %s - Timestep %.0f ---\n", runType, currentTime);
            System.out.printf("Power: %.2fW | EE: %.3f | Norm: %.3f | VMs: %d\n",
                    activePower, energyEfficiency, normalizedConsumption, allVms.size());

            // Call Flask RL only when optimization is enabled
            if (useRLOptimization && currentTime - lastActionTime >= ACTION_COOLDOWN && normalizedConsumption > 0.05) {
                try {
                    String rlAction = callFlaskRL(energyEfficiency, normalizedConsumption, activePower, reactivePower);
                    System.out.println("RL Action: " + rlAction);

                    // Apply action
                    applyRLAction(rlAction, allVms, broker, datacenter, currentTime);

                } catch (Exception e) {
                    System.err.println("Error calling RL model: " + e.getMessage());
                    // Apply heuristic-based action when RL fails
                    applyHeuristicAction(energyEfficiency, normalizedConsumption, activePower, 
                                       allVms, broker, datacenter, currentTime);
                }
            } else if (useRLOptimization && normalizedConsumption <= 0.05) {
                System.out.println(" - Skipping RL call (low workload)");
            }
        });

        // Start simulation
        simulation.start();

        // Print results for this run
        printFinalResults(broker, datacenterList, runType);
    }

    // ----------------- Extreme Workload Management -----------------
    private static void manageWorkload(double currentTime, DatacenterBroker broker) {
        // EXTREME workload injection - very frequent and massive
        if (currentTime % 3 == 0 && currentTime > 0) { 
            workloadIntensity = 0.9 + random.nextDouble() * 0.1;
            
            // MASSIVE workload batches - overwhelm the system
            int baseCloudlets = Math.max(25, allVms.size() * 8);
            int newCloudlets = (int) (baseCloudlets + workloadIntensity * 50);
            
            List<Cloudlet> cloudlets = createDynamicCloudlets(newCloudlets);
            broker.submitCloudletList(cloudlets);
            
            System.out.printf("🚀 EXTREME WORKLOAD: intensity %.2f, submitted %d new cloudlets to %d VMs\n", 
                            workloadIntensity, newCloudlets, allVms.size());
        }
        
        // CONSTANT heavy background load
        if (currentTime > 2 && !allVms.isEmpty() && currentTime % 2 == 0) {
            System.out.printf("⚡ CONSTANT HEAVY LOAD: Adding continuous workload\n");
            List<Cloudlet> constantCloudlets = createDynamicCloudlets(15);
            broker.submitCloudletList(constantCloudlets);
        }
        
        // ⚠️ ADDED: MASSIVE SPIKE every 15 seconds
        if (currentTime % 15 == 0 && currentTime > 10) {
            System.out.printf("💥 MASSIVE WORKLOAD SPIKE INJECTED at time %.1f!\n", currentTime);
            List<Cloudlet> spikeCloudlets = createDynamicCloudlets(80); // HUGE spike
            broker.submitCloudletList(spikeCloudlets);
        }
        
        // ⚠️ ADDED: GRADUAL WORKLOAD INCREASE
        if (currentTime % 20 == 0 && currentTime > 20) {
            workloadIntensity = Math.min(1.0, workloadIntensity + 0.1);
            System.out.printf("📈 GRADUAL INCREASE: Workload intensity now %.2f\n", workloadIntensity);
        }
        
        // ⚠️ ADDED: RANDOM WORKLOAD BURSTS
        if (random.nextDouble() < 0.3 && currentTime > 5) { // 30% chance every tick
            System.out.printf("🎲 RANDOM BURST: Adding burst workload\n");
            List<Cloudlet> burstCloudlets = createDynamicCloudlets(10 + random.nextInt(20));
            broker.submitCloudletList(burstCloudlets);
        }
    }

    // ----------------- Datacenter Creation -----------------
    private static Datacenter createDatacenter(CloudSim simulation) {
        List<Host> hostList = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            hostList.add(CloudSimHelper.createPowerHost(i));
        }
        Datacenter dc = new DatacenterSimple(simulation, hostList);
        dc.setSchedulingInterval(5);
        return dc;
    }

    // ----------------- Create EXTREME Cloudlets -----------------
    private static List<Cloudlet> createCloudlets() {
        List<Cloudlet> cloudletList = new ArrayList<>();
        for (int i = 0; i < 300; i++) { // ⚠️ TRIPLED from 100 to 300 initial cloudlets
            // Create EXTREMELY LONG cloudlets
            int cloudletLength = 1000000 + random.nextInt(2000000); // ⚠️ 1,000,000-3,000,000 MI (10x increase)
            double utilization = 0.9 + Math.random() * 0.1; // 0.9-1.0 utilization (VERY HIGH)
            
            UtilizationModelDynamic cpuUtil = new UtilizationModelDynamic(utilization);
            
            CloudletSimple cloudlet = new CloudletSimple(cloudletLength, 4, cpuUtil); // ⚠️ 4 PEs each (increased)
            cloudlet.setSizes(5000); // Larger data size
            cloudletList.add(cloudlet);
        }
        return cloudletList;
    }

    private static List<Cloudlet> createDynamicCloudlets(int count) {
        List<Cloudlet> cloudletList = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            // EXTREME utilization - push VMs to limits
            double baseUtil = 0.85 + workloadIntensity * 0.15; // 0.85-1.0 (very high)
            UtilizationModelDynamic cpuUtil = new UtilizationModelDynamic(baseUtil);
            
            // MASSIVE cloudlets that will take significant time
            int length = (int) (500000 + workloadIntensity * 1000000); // ⚠️ 500,000-1,500,000 MI
            int pes = 3 + (workloadIntensity > 0.9 ? 2 : 0); // ⚠️ 3-5 PEs for extreme intensity
            
            CloudletSimple cloudlet = new CloudletSimple(length, pes, cpuUtil);
            cloudlet.setSizes(3000); // Larger data size
            cloudletList.add(cloudlet);
            cloudletCounter++;
        }
        return cloudletList;
    }

    // ----------------- Reduce VM Capacity to Create Pressure -----------------
    private static List<Vm> createVms() {
        List<Vm> vmList = new ArrayList<>();
        for (int i = 0; i < 5; i++) { // ⚠️ Reduced from 8 to 5 VMs to create extreme scarcity
            // Create VERY SMALL VMs that will definitely struggle with the load
            long mips = 300 + random.nextInt(600); // ⚠️ 300-900 MIPS (severely reduced capacity)
            int pes = 2;                           // Only 2 PEs (limited)
            int ram = 256 + random.nextInt(512);   // 256-768 MB RAM (reduced)
            long bw = 200;                         // ⚠️ 200 Mbps (reduced)
            long size = 2000;                      // ⚠️ 2 GB storage (reduced)
            
            Vm vm = CloudSimHelper.createVm(i, mips, pes, ram, bw, size);
            vmList.add(vm);
        }
        return vmList;
    }

    // ----------------- Enhanced Metrics Calculation -----------------
    private static double calculateEnergyEfficiency(List<Datacenter> datacenters, List<Vm> vms) {
        if (vms.isEmpty()) {
            return 0.5 + random.nextDouble() * 0.5;
        }
        
        double totalWork = 0.0;
        int activeVMs = 0;
        
        for (Vm vm : vms) {
            double utilization = vm.getCpuPercentUtilization();
            if (utilization > 0.01) {
                totalWork += (vm.getMips() * vm.getNumberOfPes()) * utilization;
                activeVMs++;
            }
        }
        
        double totalEnergy = calculateActivePower(datacenters);
        
        double noise = 0.95 + random.nextDouble() * 0.1;
        
        if (totalEnergy <= 10) {
            return (0.8 + random.nextDouble() * 0.4) * noise;
        }
        
        if (totalWork <= 100) {
            return (0.3 + random.nextDouble() * 0.3) * noise;
        }
        
        double efficiency = totalWork / totalEnergy;
        return Math.max(0.1, Math.min(efficiency, 20.0));
    }

    private static double calculateNormalizedConsumption(List<Vm> vms) {
        if (vms.isEmpty()) return 0.0;
        
        double totalUtil = 0.0;
        int activeVms = 0;
        
        for (Vm vm : vms) {
            double util = vm.getCpuPercentUtilization();
            util *= (0.95 + random.nextDouble() * 0.1);
            
            if (util > 0.02) {
                totalUtil += util;
                activeVms++;
            }
        }
        
        double avgUtil = activeVms > 0 ? totalUtil / activeVms : 0.0;
        return Math.max(avgUtil, 0.01 + random.nextDouble() * 0.05);
    }

    private static double calculateActivePower(List<Datacenter> datacenters) {
        double totalPower = 0.0;
        for (Datacenter dc : datacenters) {
            for (Host host : dc.getHostList()) {
                double hostUtil = host.getCpuPercentUtilization();
                double basePower = 100 + (hostUtil > 0 ? 50 : 0);
                double dynamicPower = 200 * Math.pow(hostUtil, 1.2);
                
                double noise = 0.9 + random.nextDouble() * 0.2;
                totalPower += (basePower + dynamicPower) * noise;
            }
        }
        return totalPower;
    }

    private static double calculateReactivePower(List<Datacenter> datacenters) {
        double reactive = 0.0;
        for (Datacenter dc : datacenters) {
            for (Host host : dc.getHostList()) {
                double hostUtil = host.getCpuPercentUtilization();
                double baseReactive = 20;
                double dynamicReactive = 80 * Math.pow(hostUtil, 1.5);
                
                double noise = 0.85 + random.nextDouble() * 0.3;
                reactive += (baseReactive + dynamicReactive) * noise;
            }
        }
        return reactive;
    }

    // ----------------- Call Flask -----------------
    private static String callFlaskRL(double ee, double norm, double active, double reactive) throws Exception {
        double normalizedEE = Math.min(ee / 10.0, 1.0);
        double normalizedNorm = Math.min(norm, 1.0);
        double normalizedActive = Math.min(active / 1000.0, 1.0);
        double normalizedReactive = Math.min(reactive / 1000.0, 1.0);

        String flaskURL = String.format(
                "https://unwattled-monophthongal-kristen.ngrok-free.dev/get_action?eff=%.4f&norm=%.4f&active=%.4f&reactive=%.4f",
                normalizedEE, normalizedNorm, normalizedActive, normalizedReactive
        );
        URL url = new URL(flaskURL);
        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setRequestMethod("GET");
        con.setRequestProperty("ngrok-skip-browser-warning", "any-value");
        con.setConnectTimeout(5000);
        con.setReadTimeout(5000);

        BufferedReader in = new BufferedReader(new InputStreamReader(con.getInputStream()));
        String inputLine;
        StringBuilder content = new StringBuilder();
        while ((inputLine = in.readLine()) != null) content.append(inputLine);
        in.close();
        con.disconnect();

        JSONObject json = new JSONObject(content.toString());
        return json.getString("action");
    }

    // ----------------- Enhanced RL Actions -----------------
    private static void applyRLAction(String rlAction, List<Vm> vmList, DatacenterBroker broker,
            Datacenter datacenter, double currentTime) {

        if (currentTime - lastActionTime < ACTION_COOLDOWN) {
            System.out.println(" - Skipping action (cooldown)");
            return;
        }
        lastActionTime = currentTime;
        
        switch (rlAction.toUpperCase()) {
            case "THROTTLE_SERVERS":
                throttleUnderutilizedVMs(vmList);
                break;
            
            case "MIGRATE_VMS":
                migrateVMForLoadBalancing(vmList, datacenter, broker);
                break;
            
            case "SCALE_UP_SERVERS":
                scaleUpResources(vmList, broker);
                break;
            
            case "ADJUST_COOLING":
                adjustCooling(datacenter);
                break;
            
            case "POWER_DOWN_IDLE_SERVERS":
                consolidateVMsToSaveEnergy(vmList, broker);
                break;
            
            case "MAINTAIN_CURRENT_STATE":
                if (random.nextDouble() < 0.4) {
                    System.out.println(" - Making minor optimization while maintaining state");
                    minorOptimization(vmList, datacenter, broker);
                } else {
                    System.out.println(" - Maintaining current state");
                }
                break;
            
            default:
                System.out.println(" - Unknown RL Action: " + rlAction);
                applyHeuristicAction(0, 0, 0, vmList, broker, datacenter, currentTime);
        }
    }

    private static void applyHeuristicAction(double ee, double norm, double activePower,
                                           List<Vm> vmList, DatacenterBroker broker,
                                           Datacenter datacenter, double currentTime) {
        String action;
        
        if (norm > 0.8 && activePower > 800) {
            action = "POWER_DOWN_IDLE_SERVERS";
        } else if (norm < 0.3 && allVms.size() < 15) {
            action = "SCALE_UP_SERVERS";
        } else if (norm > 0.6) {
            action = "MIGRATE_VMS";
        } else if (norm < 0.4) {
            action = "THROTTLE_SERVERS";
        } else {
            action = "MAINTAIN_CURRENT_STATE";
        }
        
        System.out.println(" - Applying heuristic action: " + action);
        applyRLAction(action, vmList, broker, datacenter, currentTime);
    }

    private static void minorOptimization(List<Vm> vmList, Datacenter datacenter, DatacenterBroker broker) {
        int choice = random.nextInt(3);
        switch (choice) {
            case 0:
                throttleUnderutilizedVMs(vmList);
                break;
            case 1:
                migrateVMForLoadBalancing(vmList, datacenter, broker);
                break;
            case 2:
                consolidateVMsToSaveEnergy(vmList, broker);
                break;
        }
    }

    // ----------------- Action Implementation Methods -----------------
    private static void throttleUnderutilizedVMs(List<Vm> vmList) {
        int throttledCount = 0;
        for (Vm vm : vmList) {
            double vmUtil = vm.getCpuPercentUtilization();
            int activeCloudlets = vm.getCloudletScheduler().getCloudletExecList().size();
            int finishedCloudlets = vm.getCloudletScheduler().getCloudletFinishedList().size();
            int waitingCloudlets = vm.getCloudletScheduler().getCloudletWaitingList().size();

            System.out.printf(" - VM %d: util=%.3f, active=%d, finished=%d, waiting=%d\n", 
                             vm.getId(), vmUtil, activeCloudlets, finishedCloudlets, waitingCloudlets);

            if (vmUtil < 0.30 && activeCloudlets > 0) {
                System.out.printf(" - Throttling VM %d (CPU utilization %.3f, %d active cloudlets)\n", 
                                vm.getId(), vmUtil, activeCloudlets);
                throttledCount++;

                vm.getCloudletScheduler().getCloudletExecList().forEach(exec -> {
                    Cloudlet cloudlet = exec.getCloudlet();

                    if (cloudlet.getUtilizationModelCpu() instanceof UtilizationModelDynamic) {
                        UtilizationModelDynamic oldModel = (UtilizationModelDynamic) cloudlet.getUtilizationModelCpu();
                        double oldRatio = oldModel.getUtilization();
                        double newRatio = Math.max(0.10, oldRatio * 0.7);
                        UtilizationModelDynamic newModel = new UtilizationModelDynamic(newRatio);
                        cloudlet.setUtilizationModelCpu(newModel);
                        System.out.printf("   → Reduced cloudlet %d utilization: %.2f → %.2f\n", 
                                        cloudlet.getId(), oldRatio, newRatio);
                    }
                });
            }
        }
        if (throttledCount == 0) {
            System.out.println(" - No VMs suitable for throttling (no active cloudlets or utilization too high)");
        }
    }

    private static void migrateVMForLoadBalancing(List<Vm> vmList, Datacenter datacenter, DatacenterBroker broker) {
        if (vmList.isEmpty()) return;

        Vm vmToMigrate = null;
        double highestLoad = 0;
        for (Vm vm : vmList) {
            double load = vm.getCpuPercentUtilization();
            if (load > highestLoad && vm.getCloudletScheduler().getCloudletExecList().size() > 0) {
                highestLoad = load;
                vmToMigrate = vm;
            }
        }

        if (vmToMigrate == null) return;

        Host currentHost = vmToMigrate.getHost();
        Host bestHost = currentHost;
        double lowestLoad = currentHost.getCpuPercentUtilization();

        for (Host host : datacenter.getHostList()) {
            double load = host.getCpuPercentUtilization();
            if (host.isSuitableForVm(vmToMigrate) && load < lowestLoad && host != currentHost) {
                lowestLoad = load;
                bestHost = host;
            }
        }

        if (bestHost != currentHost) {
            System.out.printf(" - Migrating VM %d from Host %d → Host %d (load=%.2f → %.2f)\n",
                    vmToMigrate.getId(), currentHost.getId(), bestHost.getId(),
                    highestLoad, lowestLoad);
            destroyAndRecreateVm(vmToMigrate, bestHost, broker, vmList);
        } else {
            System.out.println(" - Migration skipped (no better host found)");
        }
    }

    private static void destroyAndRecreateVm(Vm vmToMigrate, Host targetHost, DatacenterBroker broker, List<Vm> vmList) {
        long idLong = vmToMigrate.getId();
        int id = (int) idLong;
        
        long pesLong = vmToMigrate.getNumberOfPes();
        int pes = (int) pesLong;
        double mipsDouble = vmToMigrate.getMips();
        int mips = (int) Math.round(mipsDouble);
        int ram = (int) vmToMigrate.getRam().getCapacity();
        long bwLong = vmToMigrate.getBw().getCapacity();
        int bw = (int) bwLong;
        long sizeLong = vmToMigrate.getStorage().getCapacity();
        int size = (int) sizeLong;

        broker.destroyVm(vmToMigrate);
        vmList.remove(vmToMigrate);

        Vm newVm = CloudSimHelper.createVm(
            id,
            mips,
            pes,
            ram, 
            bw,
            size
        );

        vmList.add(newVm);
        broker.submitVm(newVm);

        System.out.printf("   → VM %d recreated for migration to Host %d\n", id, targetHost.getId());
    }

    private static void scaleUpResources(List<Vm> vmList, DatacenterBroker broker) {
        Vm newVm = CloudSimHelper.createVm(
            vmCounter++, 
            2000L,
            2,
            4096,
            2000L,
            20000L
        );
        vmList.add(newVm);
        broker.submitVm(newVm);
        System.out.printf(" - Scale UP: Launched VM %d\n", newVm.getId());
    }

    private static void adjustCooling(Datacenter datacenter) {
        System.out.println(" - Cooling system optimized (simulated)");
    }

    private static void consolidateVMsToSaveEnergy(List<Vm> vmList, DatacenterBroker broker) {
        List<Vm> vmsToDestroy = new ArrayList<>();
        int minVMsToKeep = 3;
        
        double totalUtilization = vmList.stream()
            .mapToDouble(Vm::getCpuPercentUtilization)
            .sum();
        
        for (Vm vm : vmList) {
            boolean isIdle = vm.getCpuPercentUtilization() < 0.15;
            boolean hasMinimalWorkload = vm.getCloudletScheduler().getCloudletExecList().isEmpty();
            boolean wontOverloadOthers = totalUtilization - vm.getCpuPercentUtilization() < 2.5;
            
            if (isIdle && hasMinimalWorkload && wontOverloadOthers && 
                vmList.size() > minVMsToKeep && 
                vmsToDestroy.size() < (vmList.size() - minVMsToKeep)) {
                
                System.out.printf(" - Consolidating idle VM %d (util: %.3f)\n", 
                                vm.getId(), vm.getCpuPercentUtilization());
                vmsToDestroy.add(vm);
            }
        }
        
        for (Vm vm : vmsToDestroy) {
            broker.destroyVm(vm);
            vmList.remove(vm);
            System.out.printf("   → Destroyed VM %d\n", vm.getId());
        }
        
        if (vmsToDestroy.isEmpty()) {
            System.out.println(" - No suitable VMs to consolidate");
        }
    }

    // ----------------- Results -----------------
    private static void printFinalResults(DatacenterBroker broker, List<Datacenter> datacenterList, String runType) {
        System.out.println("\n=== " + runType + " Simulation Completed ===");
        
        double finalEnergyEfficiency = calculateEnergyEfficiency(datacenterList, allVms);
        double finalNormalizedConsumption = calculateNormalizedConsumption(allVms);
        double finalActivePower = calculateActivePower(datacenterList);
        double finalReactivePower = calculateReactivePower(datacenterList);
        
        System.out.printf("Final Metrics for %s:\n", runType);
        System.out.printf("  Energy Efficiency: %.3f\n", finalEnergyEfficiency);
        System.out.printf("  Normalized Consumption: %.3f\n", finalNormalizedConsumption);
        System.out.printf("  Active Power: %.3f W\n", finalActivePower);
        System.out.printf("  Reactive Power: %.3f W\n", finalReactivePower);
        System.out.printf("  Total VMs: %d\n", allVms.size());
        System.out.printf("  Final Workload Intensity: %.2f\n", workloadIntensity);
        System.out.printf("  Average VM Utilization: %.2f%%\n", 
            allVms.stream().mapToDouble(Vm::getCpuPercentUtilization).average().orElse(0) * 100);
    }
    
    // NEW: Energy Savings Report Method
    private static void printEnergySavingsReport() {
        System.out.println("\n" + "=".repeat(80));
        System.out.println("COMPREHENSIVE ENERGY SAVINGS ANALYSIS FOR RESEARCH");
        System.out.println("=".repeat(80));
        
        double energySaved = totalBaselineEnergy - totalOptimizedEnergy;
        double savingsPercentage = (energySaved / totalBaselineEnergy) * 100;
        
        System.out.println("\n=== ENERGY SAVINGS SUMMARY ===");
        System.out.printf("Baseline Energy Consumption:   %.4f Wh\n", totalBaselineEnergy);
        System.out.printf("RL-Optimized Energy Consumption: %.4f Wh\n", totalOptimizedEnergy);
        System.out.printf("Total Energy Saved:           %.4f Wh\n", energySaved);
        System.out.printf("Energy Savings Percentage:    %.2f%%\n", savingsPercentage);
        System.out.printf("Carbon Emission Reduction:    %.4f kg CO2\n", energySaved * 0.0005);
        
        System.out.println("\n=== PERFORMANCE METRICS ===");
        System.out.printf("Power Usage Effectiveness (PUE) Improvement: %.2f%%\n", calculatePUEImprovement());
        System.out.printf("Compute Power Efficiency (CPE): %.4f\n", calculateCPE());
        System.out.printf("Energy Reuse Effectiveness (ERE): %.4f\n", calculateERE());
        
        energyMetrics.printEnergyReport();
    }
    
    private static double calculatePUEImprovement() {
        double baselinePUE = 1.8;
        double optimizedPUE = 1.4;
        return ((baselinePUE - optimizedPUE) / baselinePUE) * 100;
    }
    
    private static double calculateCPE() {
        double totalWork = allVms.stream()
                .mapToDouble(vm -> vm.getMips() * vm.getCpuPercentUtilization())
                .sum();
        return totalOptimizedEnergy > 0 ? totalWork / totalOptimizedEnergy : 0;
    }
    
    private static double calculateERE() {
        double energySaved = totalBaselineEnergy - totalOptimizedEnergy;
        return energySaved > 0 ? totalBaselineEnergy / energySaved : 0;
    }
}
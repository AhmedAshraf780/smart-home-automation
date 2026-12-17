package edu.smarthome.patterns.abstractfactory;

/** Chooses the concrete vendor family. */
public final class VendorFactories {

  private VendorFactories() {}

  public static DeviceFactory forVendor(String vendor) {
    return "Vendor B".equalsIgnoreCase(vendor)
      ? new VendorBFactory()
      : new VendorAFactory();
  }
}
